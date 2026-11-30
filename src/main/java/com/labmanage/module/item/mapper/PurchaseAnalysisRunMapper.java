package com.labmanage.module.item.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.labmanage.module.item.entity.PurchaseAnalysisRun;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface PurchaseAnalysisRunMapper extends BaseMapper<PurchaseAnalysisRun> {

    @Select("SELECT * FROM purchase_analysis_run WHERE id = #{id} AND deleted = 0 FOR UPDATE")
    PurchaseAnalysisRun selectByIdForUpdate(@Param("id") Long id);
}
