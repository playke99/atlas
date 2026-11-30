# 实验室管理系统 U-R 图

> 表达形式：前 6 张为用户（User）—角色（Role）—功能用例，后 2 张为物料实体属性及关系。
> 范围口径：以 2026-11-24 当前代码、[系统流程图](系统流程图.md)和[权限清单](权限清单.md)为准，不采用旧 PRD 中已下线的功能。

## 一、建议绘制数量

建议共 **8 张**：6 张 U-R 图加 2 张物料属性图，不按每个页面机械拆图：

| 图号 | 内容 | 拆分理由 |
| --- | --- | --- |
| 1 | 系统用户—角色总览 | 说明四类用户、四个预置角色及教师可叠加 ADMIN 的关系 |
| 2 | 学生角色明细 | 场地只读、本人代领和本人通知，功能较集中 |
| 3 | 老师角色明细 | 场地预约、物料申领、方案和助理授权可归入一张角色图 |
| 4 | 管理员：场地与预约 | 场地台账、维修、预约审批和使用管理 |
| 5 | 管理员：物料与进货 | 物料功能较多，单独拆分避免与场地图挤在一起 |
| 6 | 运维管理员明细 | 人员、组织、角色、范围、参数和全量日志，与业务管理员明确隔离 |
| 7 | 耗材属性图 | 展示物料档案、库位库存与存放位置的属性和关系 |
| 8 | 固定资产属性图 | 展示物料档案、单台资产与当前库位的属性和关系 |

公共用例为账号密码登录、注销和刷新会话；仅实际持有多个角色的用户可以切换活动角色。学生助理是物料域内的限时业务授权，**不是第五个系统角色**。

## 二、图 1：系统用户—角色总览

```mermaid
flowchart LR
    U_STUDENT["学生用户"] --> R_STUDENT{{"STUDENT<br/>学生"}}
    U_TEACHER["教师用户"] --> R_TEACHER{{"TEACHER<br/>老师"}}
    U_ADMIN["业务管理员用户"] --> R_ADMIN{{"ADMIN<br/>业务管理员"}}
    U_OPS["运维管理员用户"] --> R_OPS{{"OPS_ADMIN<br/>运维管理员"}}

    U_TEACHER -. "经运维授权后可叠加" .-> R_ADMIN

    R_STUDENT --> F_STUDENT(["场地与预约只读<br/>本人代领与本人通知"])
    R_TEACHER --> F_TEACHER(["场地预约<br/>物料申领与方案<br/>助理授权和代领委派"])
    R_ADMIN --> F_ADMIN(["场地与预约管理<br/>物料资产与库存管理<br/>进货清单及业务日志"])
    R_OPS --> F_OPS(["人员组织与角色权限<br/>数据范围与参数配置<br/>全量操作日志"])

    AUTH["公共用例：账号密码登录、注销、刷新会话<br/>多角色用户切换本人持有的活动角色"]
    R_STUDENT -.-> AUTH
    R_TEACHER -.-> AUTH
    R_ADMIN -.-> AUTH
    R_OPS -.-> AUTH
```

## 三、图 2：学生角色 U-R 明细

```mermaid
flowchart LR
    USER["学生用户"] --> ROLE{{"STUDENT<br/>学生"}}

    subgraph SPACE["场地与预约（只读）"]
        S1(["查询场地与开放窗口"])
        S2(["查看节次占用与维修情况"])
        S3(["查看场地预约结果"])
    end

    subgraph PICKUP["本人学生代领"]
        P1(["查看本人被委派的原申领"])
        P2(["查看物料、预约时间和计划库位"])
        P3(["查看代领任务详情"])
    end

    subgraph NOTICE["本人通知"]
        N1(["查询本人通知"])
        N2(["标记通知已读"])
        N3(["接收学生代领委派通知"])
    end

    ROLE --> S1
    ROLE --> S2
    ROLE --> S3
    ROLE --> P1
    ROLE --> P2
    ROLE --> P3
    ROLE --> N1
    ROLE --> N2
    ROLE --> N3
```

**权限边界：**学生不能发起或取消场地预约，不能新建、审核、实发或归还物料；代领页面只读，实际出库仍由所属库位管理员执行。

## 四、图 3：老师角色 U-R 明细

```mermaid
flowchart LR
    USER["教师用户"] --> ROLE{{"TEACHER<br/>老师"}}

    subgraph SPACE["场地预约"]
        S1(["查询场地与可用节次"])
        S2(["发起单次预约<br/>非连续节次自动拆单"])
        S3(["发起周期预约"])
        S4(["查询、取消本人预约"])
    end

    subgraph CLAIM["本人物料申领"]
        C1(["创建、修改、取消申领"])
        C2(["再次预约历史申领"])
        C3(["选择节次并分配计划库位"])
        C4(["查询本人申领与业务链单据"])
        C5(["申请放弃部分实发后的剩余数量"])
    end

    subgraph PLAN["预设方案与助理授权"]
        P1(["查询、维护本人预设方案"])
        P2(["维护学生助理限时授权"])
        P3(["委派、改派或撤回学生代领"])
    end

    subgraph TRACK["本人跟踪信息"]
        T1(["查询本人逾期信息"])
        T2(["查询、已读本人通知"])
    end

    ROLE --> S1
    ROLE --> S2
    ROLE --> S3
    ROLE --> S4
    ROLE --> C1
    ROLE --> C2
    ROLE --> C3
    ROLE --> C4
    ROLE --> C5
    ROLE --> P1
    ROLE --> P2
    ROLE --> P3
    ROLE --> T1
    ROLE --> T2
```

**权限边界：**老师的场地和物料申请均不自动通过；不能审批自己的单据，不能执行库存管理、实发、归还或核销复核。老师账号经运维授权叠加 ADMIN 后，可切换到图 4、图 5 所示管理员视图。

## 五、图 4：管理员场地与预约 U-R 明细

```mermaid
flowchart LR
    USER["ADMIN 角色持有者"] --> ROLE{{"ADMIN<br/>业务管理员"}}

    subgraph SPACE["场地台账与维修"]
        S1(["新增、编辑、启停、删除场地"])
        S2(["导入、导出场地及查询统计"])
        S3(["维护开放窗口与维修时段"])
    end

    subgraph BOOKING["场地预约与使用"]
        B1(["查询全部场地预约"])
        B2(["审批单次与周期预约"])
        B3(["执行开门签到"])
        B4(["执行结束清点并释放占用"])
        B5(["查询场地使用台账"])
    end

    subgraph WORKSPACE["工作台与审计"]
        W1(["查看待办与最近使用记录"])
        W2(["查询业务模块操作日志"])
    end

    ROLE --> S1
    ROLE --> S2
    ROLE --> S3
    ROLE --> B1
    ROLE --> B2
    ROLE --> B3
    ROLE --> B4
    ROLE --> B5
    ROLE --> W1
    ROLE --> W2
```

**权限边界：**管理员不能审批本人提交的场地预约；批准前必须重验开放窗口、维修和有效占用。ADMIN 仅查看业务模块日志，人员、角色和参数等系统管理功能不属于 ADMIN。

## 六、图 5：管理员物料与进货 U-R 明细

```mermaid
flowchart LR
    USER["ADMIN 角色持有者"] --> ROLE{{"ADMIN<br/>业务管理员"}}

    subgraph ARCHIVE["档案、库位与库存"]
        A1(["维护物料档案与固定资产"])
        A2(["维护库位及库位负责人"])
        A3(["查询库存、期初及补货入库"])
        A4(["查询库存单据与库存流水"])
        A5(["办理库位移动、接收与退回"])
    end

    subgraph CLAIM["申领、归还与核销"]
        C1(["查询全量物料申领"])
        C2(["按所属库位审核 CHILD 子单"])
        C3(["执行分次实发与归还"])
        C4(["确认放弃剩余并关闭申领"])
        C5(["登记核销并参与双人复核"])
        C6(["查询逾期信息"])
    end

    subgraph PURCHASE["进货推荐与共享清单"]
        P1(["执行耗材进货推荐分析"])
        P2(["接受或拒绝进货推荐"])
        P3(["手工添加耗材或固定资产"])
        P4(["修改、删除、恢复及归档清单"])
        P5(["导出进货清单 Excel"])
    end

    subgraph NOTICE["本人通知"]
        N1(["查询、已读本人通知"])
    end

    ROLE --> A1
    ROLE --> A2
    ROLE --> A3
    ROLE --> A4
    ROLE --> A5
    ROLE --> C1
    ROLE --> C2
    ROLE --> C3
    ROLE --> C4
    ROLE --> C5
    ROLE --> C6
    ROLE --> P1
    ROLE --> P2
    ROLE --> P3
    ROLE --> P4
    ROLE --> P5
    ROLE --> N1
```

**权限边界：**物料写操作还要求当前用户属于实际库位；核销复核人不能是经办人。进货查询、分析、维护和导出要求全校 WRITE 数据范围。接受推荐和清单编辑只形成进货计划，不直接生成采购单、入库单或库存流水。

## 七、图 6：运维管理员 U-R 明细

```mermaid
flowchart LR
    USER["运维管理员用户"] --> ROLE{{"OPS_ADMIN<br/>运维管理员"}}

    subgraph PERSON["人员与组织"]
        P1(["管理人员账号与预录名单"])
        P2(["启停账号、重置密码"])
        P3(["维护组织部门"])
        P4(["为老师绑定或解绑 ADMIN"])
    end

    subgraph SECURITY["角色权限与数据范围"]
        S1(["查看预置角色及权限"])
        S2(["调整非 OPS_ADMIN 角色权限"])
        S3(["授予管理员数据范围"])
        S4(["发布系统策略参数"])
    end

    subgraph AUDIT["系统审计"]
        A1(["查询全量操作日志"])
    end

    ROLE --> P1
    ROLE --> P2
    ROLE --> P3
    ROLE --> P4
    ROLE --> S1
    ROLE --> S2
    ROLE --> S3
    ROLE --> S4
    ROLE --> A1
```

**权限边界：**OPS_ADMIN 不参与场地、预约、物料或进货业务；OPS_ADMIN 角色只能由 SQL 预置，其自身权限绑定锁定，普通 ADMIN 不能创建、转授或提升该角色。

## 八、图 7：耗材属性图

```mermaid
erDiagram
    MATERIAL ||--o{ STOCK_BALANCE : "按库位形成库存"
    STOCK_LOCATION ||--o{ STOCK_BALANCE : "保存库存"

    MATERIAL {
        BIGINT id PK "物料ID"
        VARCHAR material_type "固定为 CONSUMABLE"
        VARCHAR track_mode "固定为 QUANTITY"
        VARCHAR sku_code "耗材固定为空"
        VARCHAR material_name "物料名称"
        VARCHAR specification "规格型号，可空"
        VARCHAR base_unit "基本单位"
        VARCHAR quantity_mode "EXACT 或 ESTIMATE"
        TINYINT enabled "启用状态"
    }

    STOCK_BALANCE {
        BIGINT id PK "库存余额ID"
        BIGINT material_id FK "关联耗材档案"
        BIGINT location_id FK "关联库位"
        VARCHAR position_text "具体存放位置，可空"
        VARCHAR position_key "位置归一键，生成列"
        DECIMAL owned_quantity "保有数量"
        DECIMAL available_quantity "可用数量"
        INT version "乐观锁版本"
    }

    STOCK_LOCATION {
        BIGINT id PK "库位ID"
        VARCHAR location_code "库位编码，活跃行唯一"
        VARCHAR location_name "库位名称"
        VARCHAR description "库位说明，可空"
        TINYINT enabled "启用状态"
    }
```

**属性说明：**耗材按数量管理，不使用 SKU 和单台资产编码；`owned_quantity >= available_quantity >= 0`，业务数量按整数录入，数据库使用 `DECIMAL(18,3)` 保存整数值。公共审计属性为 `id/create_time/update_time/deleted/create_user_id/update_user_id`。

## 九、图 8：固定资产属性图

```mermaid
erDiagram
    MATERIAL ||--o{ FIXED_ASSET : "按单台资产建档"
    STOCK_LOCATION ||--o{ FIXED_ASSET : "作为当前所属库位"

    MATERIAL {
        BIGINT id PK "物料ID"
        VARCHAR material_type "固定为 FIXED_ASSET"
        VARCHAR track_mode "固定为 SERIAL"
        VARCHAR sku_code "固定资产 SKU，可空且唯一"
        VARCHAR material_name "资产物料名称"
        VARCHAR specification "规格型号，可空"
        VARCHAR base_unit "基本单位，通常为台"
        VARCHAR quantity_mode "数量模式"
        TINYINT enabled "启用状态"
    }

    FIXED_ASSET {
        BIGINT id PK "单台资产ID"
        BIGINT material_id FK "关联固定资产物料"
        VARCHAR asset_code UK "单台资产编码，唯一"
        DECIMAL price "单价，可空且非负"
        BIGINT location_id FK "当前所属库位"
        VARCHAR position_text "具体存放位置，可空"
        VARCHAR status "六种资产状态"
    }

    STOCK_LOCATION {
        BIGINT id PK "库位ID"
        VARCHAR location_code "库位编码，活跃行唯一"
        VARCHAR location_name "库位名称"
        VARCHAR description "库位说明，可空"
        TINYINT enabled "启用状态"
    }
```

**属性说明：**资产状态为 `IDLE` 在库、`ON_LOAN` 借出、`MAINTENANCE` 维修中、`IN_TRANSIT` 在途、`LOST` 丢失、`SCRAPPED` 已报废。资产负责人按当前库位的 `stock_location_admin` 关系派生，遗留的 `custodian_user_id` 不再由应用读写。公共审计属性与耗材一致。
