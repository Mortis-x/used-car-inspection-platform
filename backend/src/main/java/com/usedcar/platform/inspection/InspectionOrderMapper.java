package com.usedcar.platform.inspection;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface InspectionOrderMapper extends BaseMapper<InspectionOrder> {
    @Select("SELECT * FROM inspection_order WHERE id = #{id} FOR UPDATE")
    InspectionOrder selectForUpdate(Long id);
}
