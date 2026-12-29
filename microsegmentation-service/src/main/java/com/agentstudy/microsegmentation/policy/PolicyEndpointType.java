package com.agentstudy.microsegmentation.policy;

/** 策略源或目的的取值方式：单个 IP 字面量，或主机分组名（对应 hosts.host_group）。 */
public enum PolicyEndpointType {
    IP,
    GROUP
}