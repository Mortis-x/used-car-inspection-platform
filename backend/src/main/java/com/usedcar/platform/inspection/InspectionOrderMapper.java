package com.usedcar.platform.inspection;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface InspectionOrderMapper extends BaseMapper<InspectionOrder> {
    @Select("select * from inspection_order where id = #{id} for update")
    InspectionOrder lockById(Long id);
}
