package com.usedcar.platform.vehicle;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface VehicleMapper extends BaseMapper<Vehicle> {
    @Select("SELECT id FROM vehicle WHERE id = #{id} FOR UPDATE")
    Long lockById(Long id);

    @Select("SELECT * FROM vehicle WHERE id = #{id} FOR UPDATE")
    Vehicle selectForUpdate(Long id);
}
