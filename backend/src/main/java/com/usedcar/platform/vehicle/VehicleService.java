package com.usedcar.platform.vehicle;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.usedcar.platform.audit.AuditLogService;
import com.usedcar.platform.auth.AuthContext;
import com.usedcar.platform.auth.Role;
import com.usedcar.platform.common.BizException;
import com.usedcar.platform.vehicle.dto.MaintenanceRequest;
import com.usedcar.platform.vehicle.dto.VehicleSaveRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
public class VehicleService {

    private static final String SOLD = """
            EXISTS (SELECT 1 FROM intention_order i JOIN inspection_report r ON r.id = i.report_id
                    WHERE r.vehicle_id = vehicle.id AND i.status = 'ACCEPTED')
            """;

    private final VehicleMapper vehicleMapper;
    private final MaintenanceRecordMapper maintenanceRecordMapper;
    private final AuditLogService auditLogService;

    public VehicleService(VehicleMapper vehicleMapper,
                          MaintenanceRecordMapper maintenanceRecordMapper,
                          AuditLogService auditLogService) {
        this.vehicleMapper = vehicleMapper;
        this.maintenanceRecordMapper = maintenanceRecordMapper;
        this.auditLogService = auditLogService;
    }

    public Page<Vehicle> page(String keyword, Boolean enabled, Boolean sold, long pageNum, long pageSize) {
        Page<Vehicle> page = new Page<>(pageNum, pageSize);
        return vehicleMapper.selectPage(page, Wrappers.<Vehicle>query()
                .select("vehicle.*", "(" + SOLD + ") AS sold").lambda()
                .eq(enabled != null, Vehicle::getEnabled, enabled)
                .apply(Boolean.TRUE.equals(sold), SOLD)
                .apply(enabled != null, "NOT " + SOLD)
                .and(keyword != null && !keyword.isBlank(), wrapper -> wrapper
                        .like(Vehicle::getVin, keyword)
                        .or().like(Vehicle::getPlateNo, keyword)
                        .or().like(Vehicle::getBrand, keyword)
                        .or().like(Vehicle::getModel, keyword))
                .orderByDesc(Vehicle::getId));
    }

    public Vehicle get(Long id) {
        Vehicle vehicle = vehicleMapper.selectById(id);
        if (vehicle == null) {
            throw new BizException(404, "车辆不存在");
        }
        return vehicle;
    }

    @Transactional
    public Vehicle create(VehicleSaveRequest request) {
        ensureVinUnique(normalizeVin(request.vin()), null);
        Vehicle vehicle = new Vehicle();
        apply(vehicle, request);
        var principal = AuthContext.require();
        vehicle.setCreatedBy(principal.id());
        if (principal.hasRole(Role.DEALER.name())) {
            vehicle.setDealerId(principal.id());
        }
        vehicle.setEnabled(true);
        vehicleMapper.insert(vehicle);
        auditLogService.record("CREATE", "VEHICLE", vehicle.getId(),
                "建档 " + vehicle.getBrand() + " " + vehicle.getModel());
        return vehicle;
    }

    @Transactional
    public Vehicle update(Long id, VehicleSaveRequest request) {
        Vehicle vehicle = get(id);
        ensureVinUnique(normalizeVin(request.vin()), id);
        apply(vehicle, request);
        vehicleMapper.updateById(vehicle);
        auditLogService.record("UPDATE", "VEHICLE", id, "修改车辆档案");
        return vehicle;
    }

    @Transactional
    public List<Vehicle> importVehicles(List<VehicleSaveRequest> rows) {
        return rows.stream().map(this::create).toList();
    }

    @Transactional
    public Vehicle setEnabled(Long id, boolean enabled, String reason) {
        vehicleMapper.lockById(id);
        Vehicle vehicle = get(id);
        var principal = AuthContext.require();
        if (principal.hasRole(Role.DEALER.name()) && !principal.id().equals(vehicle.getDealerId())) {
            throw new BizException(403, "只能变更本车商车辆的状态");
        }
        if (vehicleMapper.selectCount(Wrappers.<Vehicle>lambdaQuery()
                .eq(Vehicle::getId, id).apply(SOLD)) > 0) {
            throw new BizException("车辆已成交，无法启用或停用");
        }
        if (Boolean.valueOf(enabled).equals(vehicle.getEnabled())) {
            return vehicle;
        }
        vehicleMapper.update(null, Wrappers.<Vehicle>lambdaUpdate()
                .eq(Vehicle::getId, id).set(Vehicle::getEnabled, enabled));
        vehicle.setEnabled(enabled);
        auditLogService.record(enabled ? "ENABLE" : "DISABLE", "VEHICLE", id, reason);
        return vehicle;
    }

    @Transactional
    public MaintenanceRecord addMaintenance(Long vehicleId, MaintenanceRequest request) {
        requireMaintenanceAccess(vehicleId);
        MaintenanceRecord record = new MaintenanceRecord();
        record.setVehicleId(vehicleId);
        applyMaintenance(record, request);
        maintenanceRecordMapper.insert(record);
        auditLogService.record("CREATE", "MAINTENANCE", record.getId(), "新增维保记录");
        return record;
    }

    @Transactional
    public MaintenanceRecord updateMaintenance(Long vehicleId, Long recordId, MaintenanceRequest request) {
        requireMaintenanceAccess(vehicleId);
        MaintenanceRecord record = maintenanceRecordMapper.selectById(recordId);
        if (record == null || !vehicleId.equals(record.getVehicleId())) {
            throw new BizException(404, "该车辆没有这条维保记录");
        }
        applyMaintenance(record, request);
        maintenanceRecordMapper.update(null, Wrappers.<MaintenanceRecord>lambdaUpdate()
                .eq(MaintenanceRecord::getId, recordId).eq(MaintenanceRecord::getVehicleId, vehicleId)
                .set(MaintenanceRecord::getRecordType, record.getRecordType())
                .set(MaintenanceRecord::getRecordDate, record.getRecordDate())
                .set(MaintenanceRecord::getMileage, record.getMileage())
                .set(MaintenanceRecord::getProvider, record.getProvider())
                .set(MaintenanceRecord::getContent, record.getContent())
                .set(MaintenanceRecord::getAmount, record.getAmount()));
        auditLogService.record("UPDATE", "MAINTENANCE", recordId, "编辑维保记录");
        return record;
    }

    private void requireMaintenanceAccess(Long vehicleId) {
        Vehicle vehicle = get(vehicleId);
        var principal = AuthContext.require();
        if (principal.hasRole(Role.DEALER.name()) && !principal.id().equals(vehicle.getDealerId())) {
            throw new BizException(403, "只能为本车商车辆添加维保记录");
        }
    }

    private void applyMaintenance(MaintenanceRecord record, MaintenanceRequest request) {
        record.setRecordType(request.recordType());
        record.setRecordDate(request.recordDate());
        record.setMileage(request.mileage());
        record.setProvider(request.provider());
        record.setContent(request.content());
        record.setAmount(request.amount());
    }

    public List<MaintenanceRecord> maintenanceList(Long vehicleId) {
        return maintenanceRecordMapper.selectList(Wrappers.<MaintenanceRecord>lambdaQuery()
                .eq(MaintenanceRecord::getVehicleId, vehicleId)
                .orderByDesc(MaintenanceRecord::getRecordDate));
    }

    private void ensureVinUnique(String vin, Long excludeId) {
        Long count = vehicleMapper.selectCount(Wrappers.<Vehicle>lambdaQuery()
                .eq(Vehicle::getVin, vin)
                .ne(excludeId != null, Vehicle::getId, excludeId));
        if (count != null && count > 0) {
            throw new BizException("该 VIN 已存在车辆档案，请勿重复建档");
        }
    }

    private String normalizeVin(String vin) {
        return vin.strip().toUpperCase(Locale.ROOT);
    }

    private void apply(Vehicle vehicle, VehicleSaveRequest request) {
        vehicle.setVin(normalizeVin(request.vin()));
        vehicle.setPlateNo(request.plateNo());
        vehicle.setBrand(request.brand());
        vehicle.setModel(request.model());
        vehicle.setColor(request.color());
        vehicle.setFirstRegDate(request.firstRegDate());
        vehicle.setMileage(request.mileage());
        vehicle.setTransferCount(request.transferCount() == null ? 0 : request.transferCount());
    }
}
