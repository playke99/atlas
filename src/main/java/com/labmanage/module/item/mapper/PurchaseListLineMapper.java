package com.labmanage.module.item.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.labmanage.module.item.entity.PurchaseListLine;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.time.Instant;

@Mapper
public interface PurchaseListLineMapper extends BaseMapper<PurchaseListLine> {

    @Select("SELECT * FROM purchase_list_line WHERE purchase_list_id = #{listId} AND material_id = #{materialId} LIMIT 1 FOR UPDATE")
    PurchaseListLine selectByListAndMaterialForUpdate(@Param("listId") Long listId, @Param("materialId") Long materialId);

    @Select("SELECT * FROM purchase_list_line WHERE id = #{id} FOR UPDATE")
    PurchaseListLine selectByIdForUpdate(@Param("id") Long id);

    @Update("UPDATE purchase_list_line SET deleted = 0, quantity = #{quantity}, source_type = #{sourceType}, "
            + "remark = #{remark}, version = version + 1, update_time = #{now}, update_user_id = #{operatorId} "
            + "WHERE id = #{id} AND version = #{expectedVersion}")
    int restoreLine(@Param("id") Long id, @Param("quantity") BigDecimal quantity,
                    @Param("sourceType") String sourceType, @Param("remark") String remark,
                    @Param("expectedVersion") Integer expectedVersion, @Param("now") Instant now,
                    @Param("operatorId") Long operatorId);
}
