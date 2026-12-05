package com.usedcar.platform.vehicle;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.usedcar.platform.auth.RequireRole;
import com.usedcar.platform.common.ApiResponse;
import com.usedcar.platform.vehicle.dto.MaintenanceRequest;
import com.usedcar.platform.vehicle.dto.VehicleSaveRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/vehicles")
public class VehicleController {

    private final VehicleService vehicleService;

    public VehicleController(VehicleService vehicleService) {
        this.vehicleService = vehicleService;
    }

    @GetMapping
    public ApiResponse<Page<Vehicle>> page(@RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) Boolean enabled,
                                           @RequestParam(required = false) Boolean sold,
                                           @RequestParam(defaultValue = "1") long page,
                                           @RequestParam(defaultValue = "10") long size) {
        return ApiResponse.ok(vehicleService.page(keyword, enabled, sold, page, size));
    }

    @GetMapping("/{id}")
    public ApiResponse<Vehicle> detail(@PathVariable Long id) {
        return ApiResponse.ok(vehicleService.get(id));
    }

    @PostMapping
    @RequireRole({"DEALER", "INSPECTOR", "OPERATOR", "ADMIN"})
    public ApiResponse<Vehicle> create(@Valid @RequestBody VehicleSaveRequest request) {
        return ApiResponse.ok(vehicleService.create(request));
    }

    @PutMapping("/{id}")
    @RequireRole({"DEALER", "INSPECTOR", "OPERATOR", "ADMIN"})
    public ApiResponse<Vehicle> update(@PathVariable Long id,
                                       @Valid @RequestBody VehicleSaveRequest request) {
        return ApiResponse.ok(vehicleService.update(id, request));
    }

    public record ImportRequest(@NotNull @Size(min = 1, max = 100)
                                List<@NotNull @Valid VehicleSaveRequest> rows) {}

    public record EnabledRequest(@NotNull Boolean enabled, @NotBlank @Size(max = 500) String reason) {}

    @PostMapping("/import")
    @RequireRole({"DEALER", "INSPECTOR", "OPERATOR", "ADMIN"})
    public ApiResponse<List<Vehicle>> importVehicles(@Valid @RequestBody ImportRequest request) {
        return ApiResponse.ok(vehicleService.importVehicles(request.rows()));
    }

    @PutMapping("/{id}/enabled")
    @RequireRole({"DEALER", "OPERATOR", "ADMIN"})
    public ApiResponse<Vehicle> setEnabled(@PathVariable Long id, @Valid @RequestBody EnabledRequest request) {
        return ApiResponse.ok(vehicleService.setEnabled(id, request.enabled(), request.reason()));
    }

    @GetMapping("/{id}/maintenance")
    public ApiResponse<List<MaintenanceRecord>> maintenance(@PathVariable Long id) {
        return ApiResponse.ok(vehicleService.maintenanceList(id));
    }

    @PostMapping("/{id}/maintenance")
    @RequireRole({"DEALER", "INSPECTOR", "OPERATOR"})
    public ApiResponse<MaintenanceRecord> addMaintenance(@PathVariable Long id,
                                                         @Valid @RequestBody MaintenanceRequest request) {
        return ApiResponse.ok(vehicleService.addMaintenance(id, request));
    }

    @PutMapping("/{id}/maintenance/{recordId}")
    @RequireRole({"DEALER", "INSPECTOR", "OPERATOR"})
    public ApiResponse<MaintenanceRecord> updateMaintenance(@PathVariable Long id, @PathVariable Long recordId,
                                                            @Valid @RequestBody MaintenanceRequest request) {
        return ApiResponse.ok(vehicleService.updateMaintenance(id, recordId, request));
    }
}
