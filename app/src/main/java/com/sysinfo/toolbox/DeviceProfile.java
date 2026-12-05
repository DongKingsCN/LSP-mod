package com.sysinfo.toolbox;

/**
 * 伪装目标机型的参数：真我 GT5 Pro（国行 RMX3888，Android 15 / realme UI 6.0）。
 *
 * 数据来源：该机型真实 build.prop 公开信息。
 * 如果你的目标应用对版本号很敏感，可以把 display 改成与你声称的系统版本一致的字符串。
 */
public final class DeviceProfile {

    public final String brand;
    public final String manufacturer;
    public final String model;
    public final String device;
    public final String product;
    public final String board;
    public final String hardware;
    public final String socModel;
    public final String socManufacturer;
    public final String display;

    public DeviceProfile(String brand,
                         String manufacturer,
                         String model,
                         String device,
                         String product,
                         String board,
                         String hardware,
                         String socModel,
                         String socManufacturer,
                         String display) {
        this.brand = brand;
        this.manufacturer = manufacturer;
        this.model = model;
        this.device = device;
        this.product = product;
        this.board = board;
        this.hardware = hardware;
        this.socModel = socModel;
        this.socManufacturer = socManufacturer;
        this.display = display;
    }

    /**
     * realme GT5 Pro / RMX3888：
     *  - board / platform : pineapple（骁龙 8 Gen 3，SM8650）
     *  - device           : RE5C37
     *  - display          : RMX3888_15.0.0.1300(CN01)（Android 15 稳定版）
     *
     * 注意：本机一加 Ace Pro 是骁龙 8+ Gen 1（cape / SM8475），
     * Java 层可以改 Build.SOC_MODEL，但 /proc/cpuinfo、GPU 驱动、内核版本改不了，
     * 强力反作弊仍可能通过硬件信息发现不一致，详见 README。
     */
    public static final DeviceProfile GT5_PRO = new DeviceProfile(
            "realme",
            "realme",
            "RMX3888",
            "RE5C37",
            "RMX3888",
            "pineapple",
            "qcom",
            "SM8650",
            "Qualcomm",
            "RMX3888_15.0.0.1300(CN01)");
}
