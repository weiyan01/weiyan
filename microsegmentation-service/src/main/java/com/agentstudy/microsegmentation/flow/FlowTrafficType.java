package com.agentstudy.microsegmentation.flow;

import java.net.Inet4Address;
import java.net.InetAddress;

/** 按地址范围划分图形视图，不判断实际公网可达性或执行网络操作。 */
public enum FlowTrafficType {
    INTERNET,
    EAST_WEST,
    UNKNOWN;

    public static FlowTrafficType classify(String sourceIp, String destinationIp) {
        // ofLiteral 只解析 IP 字面量，不解析主机名或发起 DNS 请求。
        InetAddress source = InetAddress.ofLiteral(sourceIp);
        InetAddress destination = InetAddress.ofLiteral(destinationIp);
        return internal(source) && internal(destination) ? EAST_WEST : INTERNET;
    }

    private static boolean internal(InetAddress address) {
        if (address.isLoopbackAddress() || address.isLinkLocalAddress() || address.isAnyLocalAddress()) {
            return true;
        }
        return address instanceof Inet4Address
                ? address.isSiteLocalAddress()
                : (address.getAddress()[0] & 0xfe) == 0xfc;
    }
}
