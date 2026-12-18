package com.mshd2.service;

import com.mshd2.common.ApiException;
import com.mshd2.model.DecodedCode;
import com.mshd2.model.SessionUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:mshd2test;MODE=MySQL;DB_CLOSE_DELAY=-1",
                "app.data-dir=./target/test-data",
                "app.media-dir=./target/test-data/media"
        }
)
@Transactional
class CodecServiceTest {
    @Autowired
    CodecService codecService;

    @Autowired
    RecordService recordService;

    @Autowired
    AuthService authService;

    @Test
    void decodesSpecificationExample() {
        DecodedCode decoded = codecService.decode("632626200206202105220204001010302001");
        assertEquals("632626200206", decoded.geoCode());
        assertEquals(LocalDateTime.of(2021, 5, 22, 2, 4), decoded.eventTime());
        assertEquals("101", decoded.sourceCode());
        assertEquals("0", decoded.carrierCode());
        assertEquals("302001", decoded.disasterCode());
        assertEquals("青海省", decoded.provinceName());
        assertTrue(decoded.warnings().isEmpty());
    }

    @Test
    void encodesSpecificationExample() {
        DecodedCode encoded = codecService.encode(
                "632626200206",
                LocalDateTime.of(2021, 5, 22, 2, 4),
                "101",
                "0",
                "302001"
        );
        assertEquals("632626200206202105220204001010302001", encoded.id());
        assertEquals("业务报送数据", encoded.sourceMajorName());
        assertEquals("后方地震应急指挥部", encoded.sourceSubName());
        assertEquals("砖木", encoded.disasterSubName());
        assertEquals("一般损坏面积", encoded.indicatorName());
    }

    @Test
    void rejectsInvalidCode() {
        assertThrows(ApiException.class, () -> codecService.decode("12345"));
        assertThrows(ApiException.class, () -> codecService.decode("632626200206202113250204001010302001"));
    }

    @Test
    void demoDataAndAuthAreAvailable() {
        Map<String, Object> page = recordService.search(null, null, null, null, null, null, null, 1, 10);
        assertNotNull(page.get("total"));
        assertTrue(((Number) page.get("total")).longValue() > 0);

        SessionUser admin = authService.login("admin", "admin123");
        assertEquals("ADMIN", admin.role());
        assertThrows(ApiException.class, () -> authService.login("admin", "wrong-password"));
    }

    @Test
    void passwordHashIsSaltedAndVerifiable() {
        String hash1 = PasswordService.hash("demo-password");
        String hash2 = PasswordService.hash("demo-password");
        assertFalse(hash1.equals(hash2));
        assertTrue(PasswordService.verify("demo-password", hash1));
        assertFalse(PasswordService.verify("other-password", hash1));
    }
}
