package com.usedcar.platform.intention;

import com.usedcar.platform.intention.dto.IntentionRow;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface IntentionOrderMapper extends BaseMapper<IntentionOrder> {
    @Select("SELECT * FROM intention_order WHERE id = #{id} FOR UPDATE")
    IntentionOrder selectForUpdate(Long id);

    @Select("""
            SELECT i.id FROM intention_order i JOIN inspection_report r ON r.id = i.report_id
            WHERE r.vehicle_id = #{vehicleId} AND i.status = 'ACCEPTED'
            LIMIT 1 FOR UPDATE
            """)
    Long findSaleForUpdate(Long vehicleId);

    @Select("""
            SELECT i.id FROM intention_order i JOIN inspection_report r ON r.id = i.report_id
            WHERE r.vehicle_id = #{vehicleId} AND i.buyer_id = #{buyerId}
              AND i.status IN ('PENDING', 'COUNTERED')
            LIMIT 1 FOR UPDATE
            """)
    Long findOpenForBuyer(@Param("vehicleId") Long vehicleId, @Param("buyerId") Long buyerId);

    @Select("""
            SELECT i.id FROM intention_order i JOIN inspection_report r ON r.id = i.report_id
            WHERE r.vehicle_id = #{vehicleId} AND i.status IN ('PENDING', 'COUNTERED')
            ORDER BY i.id FOR UPDATE
            """)
    List<Long> selectOpenForVehicle(Long vehicleId);

    @Select("""
            SELECT EXISTS (
                SELECT 1 FROM intention_order i JOIN inspection_report r ON r.id = i.report_id
                WHERE r.vehicle_id = #{vehicleId} AND i.status = 'ACCEPTED'
            )
            """)
    boolean hasSale(Long vehicleId);


    @Select("""
            select status from intention_order
            where report_id = #{reportId} and buyer_id = #{buyerId}
              and status in ('PENDING', 'COUNTERED', 'ACCEPTED')
            order by id desc limit 1
            """)
    String existingOfferStatus(@Param("reportId") Long reportId, @Param("buyerId") Long buyerId);

    @Select("""
            <script>
            select i.id, i.report_id, i.buyer_id, i.offer_price, i.dealer_reply_price,
                   i.status, i.message, i.created_at, i.updated_at,
                   r.report_no, r.order_id, v.brand, v.model, v.plate_no, v.mileage,
                   b.real_name as buyer_name, d.real_name as dealer_name
            from intention_order i
            join inspection_report r on r.id = i.report_id
            join vehicle v on v.id = r.vehicle_id
            left join sys_user b on b.id = i.buyer_id
            left join sys_user d on d.id = v.dealer_id
            <where>
              <if test="buyerId != null">and i.buyer_id = #{buyerId}</if>
              <if test="dealerId != null">and (v.dealer_id = #{dealerId} or v.dealer_id is null)</if>
            </where>
            order by i.id desc
            </script>
            """)
    List<IntentionRow> selectRows(@Param("buyerId") Long buyerId, @Param("dealerId") Long dealerId);
}
