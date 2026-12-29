package com.agentstudy.common.finding;

/** 主机视角查询的固定分类及数据库表白名单。 */
public interface HostFindingItem {
    String name();

    String getLabel();

    String getTableName();
}
