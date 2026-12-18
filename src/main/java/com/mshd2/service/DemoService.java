package com.mshd2.service;

import com.mshd2.model.DecodedCode;
import com.mshd2.model.SessionUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Map;

@Service
public class DemoService {
    private static final SessionUser SYSTEM = new SessionUser(0L, "system", "演示数据", "ADMIN", null);
    private static final LocalDateTime QINGHAI_TIME = LocalDateTime.of(2021, 5, 22, 2, 4, 0);
    private static final LocalDateTime HEBEI_TIME = LocalDateTime.of(2021, 5, 22, 2, 4, 0);
    private static final LocalDateTime SICHUAN_TIME = LocalDateTime.of(2024, 1, 1, 12, 0, 0);
    private static final LocalDateTime SHANXI_TIME = LocalDateTime.of(2024, 1, 2, 8, 30, 0);
    private static final LocalDateTime YUNNAN_TIME = LocalDateTime.of(2024, 1, 3, 16, 20, 0);

    private final JdbcTemplate jdbc;
    private final CodecService codec;
    private final RecordService recordService;
    private final DemoMediaFactory mediaFactory;

    public DemoService(JdbcTemplate jdbc, CodecService codec, RecordService recordService,
                       DemoMediaFactory mediaFactory) {
        this.jdbc = jdbc;
        this.codec = codec;
        this.recordService = recordService;
        this.mediaFactory = mediaFactory;
    }

    public void seedIfEmpty() {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM disaster_record", Integer.class);
        if (count == null || count == 0) {
            seed();
        }
    }

    public Map<String, Object> reset() {
        recordService.clearAllForDemo();
        seed();
        return recordService.stats();
    }

    private void seed() {
        String qh = "632626200206";
        String hb = "130126200206";
        String sc = "510104200206";
        String sx = "140105200206";
        String yn = "530102200206";

        // 青海玛多 2021-05-22：震情、人员、房屋、生命线、次生灾害
        text(qh, QINGHAI_TIME, "101", "101001", "青海省果洛藏族自治州玛多县");
        text(qh, QINGHAI_TIME, "101", "101002", "2021-05-22 02:04:00");
        text(qh, QINGHAI_TIME, "101", "101003", "7.4");
        text(qh, QINGHAI_TIME, "101", "101004", "17");
        text(qh, QINGHAI_TIME, "101", "101005", "9");
        text(qh, QINGHAI_TIME, "101", "201001", "12");
        text(qh, QINGHAI_TIME, "101", "201002", "严重");
        text(qh, QINGHAI_TIME, "101", "301001", "1500");
        text(qh, QINGHAI_TIME, "101", "302001", "3200");
        text(qh, QINGHAI_TIME, "101", "302002", "860");
        text(qh, QINGHAI_TIME, "101", "401001", "4");
        text(qh, QINGHAI_TIME, "101", "402002", "3个乡镇");
        text(qh, QINGHAI_TIME, "101", "501001", "120");
        text(qh, QINGHAI_TIME, "101", "502002", "2处");
        image(qh, QINGHAI_TIME, "120", "302001", "现场照片：砖木房屋受损（初次上报）",
                "青海玛多 · 房屋受损", "2021-05-22 02:04", 0);
        audio(qh, QINGHAI_TIME, "200", "203001", "网络语音上报：人员失踪");
        video(qh, QINGHAI_TIME, "202", "503002", "舆情视频：泥石流现场");
        text(qh, QINGHAI_TIME, "400", "305003", "承载体排查：房屋受损程度中等", 100);
        other(qh, QINGHAI_TIME, "300", "305003", "其他载体：现场排查表", 100);
        text(qh, QINGHAI_TIME, "202", "203002", "失踪人员核查中");

        // 同一 ID 的复核更新，演示“新数据覆盖旧值 + 历史留痕”
        image(qh, QINGHAI_TIME, "120", "302001", "现场照片：砖木房屋受损（复核）",
                "青海玛多 · 房屋受损复核", "2021-05-22 02:04", 0);

        // 河北灵寿
        text(hb, HEBEI_TIME, "101", "201001", "3");
        text(hb, HEBEI_TIME, "101", "301002", "120");
        image(hb, HEBEI_TIME, "120", "303001", "现场照片：砖混房屋裂缝",
                "河北灵寿 · 房屋裂缝", "2021-05-22 02:04", 1);
        text(hb, HEBEI_TIME, "200", "301003", "中等");
        text(hb, HEBEI_TIME, "202", "403002", "2处");
        text(hb, HEBEI_TIME, "400", "504001", "80");
        audio(hb, HEBEI_TIME, "300", "507003", "语音说明：其他次生灾害");
        text(hb, HEBEI_TIME, "101", "405002", "1个小区");

        // 四川成都
        text(sc, SICHUAN_TIME, "101", "101003", "5.8");
        text(sc, SICHUAN_TIME, "101", "101004", "10");
        text(sc, SICHUAN_TIME, "101", "201001", "5");
        image(sc, SICHUAN_TIME, "120", "304001", "现场照片：框架结构房屋",
                "四川成都 · 房屋排查", "2024-01-01 12:00", 2);
        text(sc, SICHUAN_TIME, "200", "304002", "60");
        text(sc, SICHUAN_TIME, "202", "503001", "45");
        text(sc, SICHUAN_TIME, "400", "304003", "轻微");
        video(sc, SICHUAN_TIME, "300", "506002", "视频：地面沉降监测");

        // 山西太原
        text(sx, SHANXI_TIME, "101", "101003", "4.2");
        text(sx, SHANXI_TIME, "101", "201001", "1");
        text(sx, SHANXI_TIME, "101", "301001", "300");
        image(sx, SHANXI_TIME, "120", "302002", "现场照片：砖木房屋",
                "山西太原 · 房屋受损", "2024-01-02 08:30", 0);
        text(sx, SHANXI_TIME, "200", "402001", "2");
        text(sx, SHANXI_TIME, "202", "505002", "1处");
        text(sx, SHANXI_TIME, "400", "305003", "轻微");

        // 云南昆明
        text(yn, YUNNAN_TIME, "101", "101003", "4.8");
        text(yn, YUNNAN_TIME, "101", "101004", "12");
        text(yn, YUNNAN_TIME, "101", "201001", "2");
        image(yn, YUNNAN_TIME, "120", "303002", "现场照片：砖混房屋",
                "云南昆明 · 房屋受损", "2024-01-03 16:20", 1);
        text(yn, YUNNAN_TIME, "200", "401002", "1个乡镇");
        text(yn, YUNNAN_TIME, "202", "502001", "30", 100);
    }

    private void text(String geo, LocalDateTime time, String source, String disaster, String description) {
        text(geo, time, source, disaster, description, 0);
    }

    private void text(String geo, LocalDateTime time, String source, String disaster,
                      String description, int oldDays) {
        DecodedCode decoded = codec.encode(geo, time, source, "0", disaster);
        recordService.saveDecoded(decoded, description, null, null, 0, null, SYSTEM, oldDays(oldDays));
    }

    private void image(String geo, LocalDateTime time, String source, String disaster, String description,
                       String title, String subtitle, int variant) {
        try {
            DecodedCode decoded = codec.encode(geo, time, source, "1", disaster);
            DemoMediaFactory.MediaInfo media = mediaFactory.image(decoded.id(), title, subtitle, variant);
            recordService.saveDecoded(decoded, description, media.mediaPath(), media.mediaName(),
                    media.size(), media.mime(), SYSTEM, null);
        } catch (IOException e) {
            throw new IllegalStateException("生成演示图片失败", e);
        }
    }

    private void audio(String geo, LocalDateTime time, String source, String disaster, String description) {
        try {
            DecodedCode decoded = codec.encode(geo, time, source, "2", disaster);
            DemoMediaFactory.MediaInfo media = mediaFactory.audio(decoded.id());
            recordService.saveDecoded(decoded, description, media.mediaPath(), media.mediaName(),
                    media.size(), media.mime(), SYSTEM, null);
        } catch (IOException e) {
            throw new IllegalStateException("生成演示音频失败", e);
        }
    }

    private void video(String geo, LocalDateTime time, String source, String disaster, String description) {
        try {
            DecodedCode decoded = codec.encode(geo, time, source, "3", disaster);
            DemoMediaFactory.MediaInfo media = mediaFactory.video(decoded.id());
            recordService.saveDecoded(decoded, description, media.mediaPath(), media.mediaName(),
                    media.size(), media.mime(), SYSTEM, null);
        } catch (IOException e) {
            throw new IllegalStateException("生成演示视频失败", e);
        }
    }

    private void other(String geo, LocalDateTime time, String source, String disaster, String description,
                       int oldDays) {
        try {
            DecodedCode decoded = codec.encode(geo, time, source, "4", disaster);
            String content = "MSHD 2.0 演示文档\n内容：" + description + "\n编码：" + decoded.id();
            DemoMediaFactory.MediaInfo media = mediaFactory.other(decoded.id(), content);
            recordService.saveDecoded(decoded, description, media.mediaPath(), media.mediaName(),
                    media.size(), media.mime(), SYSTEM, oldDays(oldDays));
        } catch (IOException e) {
            throw new IllegalStateException("生成演示文件失败", e);
        }
    }

    private LocalDateTime oldDays(int days) {
        return days > 0 ? LocalDateTime.now().minusDays(days) : null;
    }
}
