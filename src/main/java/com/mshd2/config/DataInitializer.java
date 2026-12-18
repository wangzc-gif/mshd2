package com.mshd2.config;

import com.mshd2.service.AuditService;
import com.mshd2.service.DemoService;
import com.mshd2.service.PasswordService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class DataInitializer implements CommandLineRunner {
    private final JdbcTemplate jdbc;
    private final DemoService demoService;
    private final AuditService auditService;

    public DataInitializer(JdbcTemplate jdbc, DemoService demoService, AuditService auditService) {
        this.jdbc = jdbc;
        this.demoService = demoService;
        this.auditService = auditService;
    }

    @Override
    public void run(String... args) {
        seedSources();
        seedCarriers();
        seedCategories();
        seedIndicators();
        seedGeo();
        seedRetention();
        seedUsers();
        demoService.seedIfEmpty();
        auditService.log("system", "SYSTEM_INIT", "系统启动并检查演示数据", "system");
    }

    private void seedSources() {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM source_dict", Integer.class);
        if (count != null && count > 0) {
            return;
        }
        String[][] rows = {
                {"100", "1", "业务报送数据", "00", "前方地震应急指挥部"},
                {"101", "1", "业务报送数据", "01", "后方地震应急指挥部"},
                {"120", "1", "业务报送数据", "20", "应急指挥技术系统"},
                {"121", "1", "业务报送数据", "21", "社会服务工程应急救援系统"},
                {"140", "1", "业务报送数据", "40", "危险区预评估工作组"},
                {"141", "1", "业务报送数据", "41", "地震应急指挥技术协调组"},
                {"142", "1", "业务报送数据", "42", "震后政府信息支持工作项目组"},
                {"180", "1", "业务报送数据", "80", "灾情快速上报接收处理系统"},
                {"181", "1", "业务报送数据", "81", "地方地震局应急信息服务相关技术系统"},
                {"199", "1", "业务报送数据", "99", "其他"},
                {"200", "2", "泛在感知数据", "00", "互联网感知"},
                {"201", "2", "泛在感知数据", "01", "通信网感知"},
                {"202", "2", "泛在感知数据", "02", "舆情网感知"},
                {"203", "2", "泛在感知数据", "03", "电力系统感知"},
                {"204", "2", "泛在感知数据", "04", "交通系统感知"},
                {"205", "2", "泛在感知数据", "05", "其他"},
                {"300", "3", "其他数据", "00", "其他"},
                {"400", "4", "承载体基础数据", "00", "承载体基础数据"}
        };
        List<Object[]> args = new ArrayList<>();
        int order = 1;
        for (String[] row : rows) {
            args.add(new Object[]{row[0], row[1], row[2], row[3], row[4], true, order++});
        }
        jdbc.batchUpdate("INSERT INTO source_dict(code, major_code, major_name, sub_code, sub_name, enabled, sort_order) VALUES (?, ?, ?, ?, ?, ?, ?)", args);
    }

    private void seedCarriers() {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM carrier_dict", Integer.class);
        if (count != null && count > 0) {
            return;
        }
        jdbc.batchUpdate("INSERT INTO carrier_dict(code, name) VALUES (?, ?)", List.of(
                new Object[]{"0", "文字"},
                new Object[]{"1", "图像"},
                new Object[]{"2", "音频"},
                new Object[]{"3", "视频"},
                new Object[]{"4", "其他"}
        ));
    }

    private void seedCategories() {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM disaster_category", Integer.class);
        if (count != null && count > 0) {
            return;
        }
        String[][] rows = {
                {"101", "1", "震情", "01", "震情信息"},
                {"201", "2", "人员伤亡及失踪", "01", "死亡"},
                {"202", "2", "人员伤亡及失踪", "02", "受伤"},
                {"203", "2", "人员伤亡及失踪", "03", "失踪"},
                {"301", "3", "房屋破坏", "01", "土木"},
                {"302", "3", "房屋破坏", "02", "砖木"},
                {"303", "3", "房屋破坏", "03", "砖混"},
                {"304", "3", "房屋破坏", "04", "框架"},
                {"305", "3", "房屋破坏", "05", "其他"},
                {"401", "4", "生命线工程灾情", "01", "交通"},
                {"402", "4", "生命线工程灾情", "02", "供水"},
                {"403", "4", "生命线工程灾情", "03", "输油"},
                {"404", "4", "生命线工程灾情", "04", "燃气"},
                {"405", "4", "生命线工程灾情", "05", "电力"},
                {"406", "4", "生命线工程灾情", "06", "通信"},
                {"407", "4", "生命线工程灾情", "07", "水利"},
                {"501", "5", "次生灾害", "01", "崩塌"},
                {"502", "5", "次生灾害", "02", "滑坡"},
                {"503", "5", "次生灾害", "03", "泥石流"},
                {"504", "5", "次生灾害", "04", "岩溶塌陷"},
                {"505", "5", "次生灾害", "05", "地裂缝"},
                {"506", "5", "次生灾害", "06", "地面沉降"},
                {"507", "5", "次生灾害", "07", "其他（沙土液化、火灾、毒气泄露、爆炸、环境污染、瘟疫、海啸等）"}
        };
        List<Object[]> args = new ArrayList<>();
        int order = 1;
        for (String[] row : rows) {
            args.add(new Object[]{row[0], row[1], row[2], row[3], row[4], order++});
        }
        jdbc.batchUpdate("INSERT INTO disaster_category(code, major_code, major_name, sub_code, sub_name, sort_order) VALUES (?, ?, ?, ?, ?, ?)", args);
    }

    private void seedIndicators() {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM disaster_indicator", Integer.class);
        if (count != null && count > 0) {
            return;
        }
        insertIndicators("101", new String[]{"地理位置", "", ""}, new String[]{"时间", "", ""},
                new String[]{"震级", "级", ""}, new String[]{"震源深度", "km", ""}, new String[]{"烈度", "度", ""});
        for (String category : new String[]{"201", "202", "203"}) {
            insertIndicators(category, new String[]{"受灾人数", "人", ""}, new String[]{"受灾程度", "", ""});
        }
        for (String category : new String[]{"301", "302", "303", "304", "305"}) {
            insertIndicators(category, new String[]{"一般损坏面积", "平方米", ""}, new String[]{"严重损坏面积", "平方米", ""},
                    new String[]{"受灾程度", "", ""});
        }
        for (String category : new String[]{"401", "402", "403", "404", "405", "406", "407"}) {
            insertIndicators(category, new String[]{"受灾设施数", "处", ""}, new String[]{"受灾范围", "", ""},
                    new String[]{"受灾程度", "", ""});
        }
        for (String category : new String[]{"501", "502", "503", "504", "505", "506", "507"}) {
            insertIndicators(category, new String[]{"灾害损失", "万元", ""}, new String[]{"灾害范围", "", ""},
                    new String[]{"受灾程度", "", ""});
        }
    }

    private void insertIndicators(String category, String[]... indicators) {
        List<Object[]> args = new ArrayList<>();
        int order = 1;
        for (String[] indicator : indicators) {
            args.add(new Object[]{category, String.format("%03d", order), indicator[0], indicator[1].isBlank() ? null : indicator[1], order});
            order++;
        }
        jdbc.batchUpdate("INSERT INTO disaster_indicator(category_code, indicator_code, name, unit, sort_order) VALUES (?, ?, ?, ?, ?)", args);
    }

    private void seedGeo() {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM geo_dict", Integer.class);
        if (count != null && count > 0) {
            return;
        }
        String[][] provinces = {
                {"11", "北京市"}, {"12", "天津市"}, {"13", "河北省"}, {"14", "山西省"}, {"15", "内蒙古自治区"},
                {"21", "辽宁省"}, {"22", "吉林省"}, {"23", "黑龙江省"}, {"31", "上海市"}, {"32", "江苏省"},
                {"33", "浙江省"}, {"34", "安徽省"}, {"35", "福建省"}, {"36", "江西省"}, {"37", "山东省"},
                {"41", "河南省"}, {"42", "湖北省"}, {"43", "湖南省"}, {"44", "广东省"}, {"45", "广西壮族自治区"},
                {"46", "海南省"}, {"50", "重庆市"}, {"51", "四川省"}, {"52", "贵州省"}, {"53", "云南省"},
                {"54", "西藏自治区"}, {"61", "陕西省"}, {"62", "甘肃省"}, {"63", "青海省"}, {"64", "宁夏回族自治区"},
                {"65", "新疆维吾尔自治区"}, {"71", "台湾省"}, {"81", "香港特别行政区"}, {"82", "澳门特别行政区"}
        };
        List<Object[]> args = new ArrayList<>();
        for (String[] p : provinces) {
            args.add(new Object[]{p[0], "PROVINCE", p[1], null});
        }
        String[][] regions = {
                {"1301", "CITY", "石家庄市", "13"},
                {"130126", "COUNTY", "灵寿县", "1301"},
                {"130127", "COUNTY", "高邑县", "1301"},
                {"6326", "CITY", "果洛藏族自治州", "63"},
                {"632626", "COUNTY", "玛多县", "6326"},
                {"5101", "CITY", "成都市", "51"},
                {"510104", "COUNTY", "锦江区", "5101"},
                {"1401", "CITY", "太原市", "14"},
                {"140105", "COUNTY", "小店区", "1401"},
                {"5301", "CITY", "昆明市", "53"},
                {"530102", "COUNTY", "五华区", "5301"}
        };
        for (String[] r : regions) {
            args.add(new Object[]{r[0], r[1], r[2], r[3]});
        }
        jdbc.batchUpdate("INSERT INTO geo_dict(code, level, name, parent_code) VALUES (?, ?, ?, ?)", args);
    }

    private void seedRetention() {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM retention_config", Integer.class);
        if (count != null && count > 0) {
            return;
        }
        jdbc.update("""
                INSERT INTO retention_config(id, enabled, retention_days, max_records, time_basis, updated_by)
                VALUES (1, TRUE, 90, 500, 'INGEST_TIME', 'system')
                """);
    }

    private void seedUsers() {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM users", Integer.class);
        if (count != null && count > 0) {
            return;
        }
        String[][] users = {
                {"admin", "admin123", "系统管理员", "ADMIN", "mshd2_admin_demo_key_2026"},
                {"dataadmin", "data123", "数据管理员", "DATA_ADMIN", "mshd2_data_demo_key_2026"},
                {"analyst", "analyst123", "可视化分析员", "ANALYST", "mshd2_analyst_demo_key_2026"},
                {"provider", "provider123", "数据提供方", "PROVIDER", "mshd2_provider_demo_key_2026"},
                {"requester", "requester123", "数据请求方", "REQUESTER", "mshd2_requester_demo_key_2026"}
        };
        List<Object[]> args = new ArrayList<>();
        for (String[] user : users) {
            args.add(new Object[]{user[0], PasswordService.hash(user[1]), user[2], user[3], true, user[4]});
        }
        jdbc.batchUpdate("INSERT INTO users(username, password_hash, display_name, role, enabled, api_key) VALUES (?, ?, ?, ?, ?, ?)", args);
    }
}
