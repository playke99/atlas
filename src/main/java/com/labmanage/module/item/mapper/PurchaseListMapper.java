package com.labmanage.module.item.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.labmanage.module.item.entity.PurchaseList;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface PurchaseListMapper extends BaseMapper<PurchaseList> {

    @Select("SELECT * FROM purchase_list WHERE status = 'OPEN' AND deleted = 0 LIMIT 1")
    PurchaseList selectOpen();

    @Select("SELECT * FROM purchase_list WHERE status = 'OPEN' AND deleted = 0 LIMIT 1 FOR UPDATE")
    PurchaseList selectOpenForUpdate();
}
