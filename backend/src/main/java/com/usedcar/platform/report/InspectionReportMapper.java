package com.usedcar.platform.report;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.usedcar.platform.report.dto.ReportMarketRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface InspectionReportMapper extends BaseMapper<InspectionReport> {
    @Select("SELECT status FROM inspection_report WHERE id = #{id} FOR UPDATE")
    String statusForUpdate(Long id);

    @Select("""
            SELECT id FROM inspection_report
            WHERE vehicle_id = #{vehicleId} AND id <> #{id}
              AND status = 'ACTIVE' AND issued_at >= #{cutoff}
            LIMIT 1 FOR UPDATE
            """)
    Long findOtherActiveForUpdate(@Param("vehicleId") Long vehicleId, @Param("id") Long id,
                                  @Param("cutoff") LocalDateTime cutoff);

    @Select("""
            select exists(select 1 from inspection_report r
                          join evidence_chain e on e.report_id = r.id and e.report_no = r.report_no
                          where r.order_id = #{orderId} and r.version > #{version}
                          and r.status in ('ACTIVE', 'SUPERSEDED'))
            """)
    boolean hasIssuedSuccessor(@Param("orderId") Long orderId, @Param("version") Integer version);

    String AVAILABLE_REPORT = """
            NOT EXISTS (
                SELECT 1 FROM intention_order i
                JOIN inspection_report sold_report ON sold_report.id = i.report_id
                WHERE sold_report.vehicle_id = v.id AND i.status = 'ACCEPTED'
            )
            """;

    @Select("""
            SELECT COUNT(*) FROM inspection_report r JOIN vehicle v ON v.id = r.vehicle_id
            WHERE r.status = 'ACTIVE' AND v.enabled = 1 AND
            """ + AVAILABLE_REPORT)
    long countAvailableReports();

    @Select("""
            <script>
            select r.report_no, r.version, r.total_score, r.grade, r.price_low, r.price_high, r.issued_at,
                   v.brand, v.model, v.plate_no, v.mileage
            from inspection_report r
            join vehicle v on v.id = r.vehicle_id
            where r.status = 'ACTIVE' and v.enabled = 1
            <if test="availableOnly">and
            """ + AVAILABLE_REPORT + """
            </if>
            <if test="keyword != null and keyword != ''">
              and (r.report_no = #{keyword} or v.brand like concat('%', #{keyword}, '%')
                   or v.model like concat('%', #{keyword}, '%')
                   or v.plate_no like concat('%', #{keyword}, '%'))
            </if>
            <if test="grade != null and grade != ''">
              and r.grade = #{grade}
            </if>
            order by r.issued_at desc
            </script>
            """)
    List<ReportMarketRow> selectMarket(@Param("keyword") String keyword, @Param("grade") String grade,
                                       @Param("availableOnly") boolean availableOnly);
}
