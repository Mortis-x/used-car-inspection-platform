package com.usedcar.platform.evidence;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface EvidenceChainMapper extends BaseMapper<EvidenceChainRecord> {
    @Select("""
            SELECT EXISTS(
                SELECT 1 FROM inspection_report r JOIN evidence_chain e ON e.report_id = r.id
                WHERE r.order_id = #{orderId} AND r.version > #{version}
                  AND r.status IN ('ACTIVE', 'SUPERSEDED') AND e.seq_no > #{sequence}
                  AND LOWER(SHA2(r.canonical_json, 256)) = e.report_hash
            )
            """)
    boolean hasSignedSuccessor(@Param("orderId") Long orderId, @Param("version") Integer version,
                               @Param("sequence") Long sequence);
}
