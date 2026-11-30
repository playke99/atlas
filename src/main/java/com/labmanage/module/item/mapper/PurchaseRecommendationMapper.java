package com.labmanage.module.item.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.labmanage.module.item.entity.PurchaseRecommendation;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface PurchaseRecommendationMapper extends BaseMapper<PurchaseRecommendation> {

    @Select("SELECT * FROM purchase_recommendation WHERE id = #{id} AND deleted = 0 FOR UPDATE")
    PurchaseRecommendation selectByIdForUpdate(@Param("id") Long id);

    @Update("UPDATE purchase_recommendation SET status = 'SUPERSEDED', update_time = #{now}, update_user_id = #{operatorId} "
            + "WHERE status = 'PENDING' AND run_id <> #{runId} AND deleted = 0")
    int supersedePendingExcept(@Param("runId") Long runId, @Param("now") java.time.Instant now,
                               @Param("operatorId") Long operatorId);
}
