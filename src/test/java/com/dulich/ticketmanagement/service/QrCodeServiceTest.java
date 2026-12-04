package com.dulich.ticketmanagement.service;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Kiểm thử Dịch vụ sinh mã QR Code vé điện tử (ZXing)")
class QrCodeServiceTest {

    private final QrCodeService qrCodeService = new QrCodeService();

    @Test
    @DisplayName("Tạo mã QR thành công ở định dạng Base64 Data URI")
    void testGenerateBase64QrCode() throws Exception {
        String testPayload = "ETICKET:ETK-AIR-100201|ROUTE:Hà Nội → Đà Nẵng|LEG:OUTBOUND";
        String qrImage = qrCodeService.generateBase64QrCode(testPayload, 200, 200);

        assertNotNull(qrImage);
        assertTrue(qrImage.startsWith("data:image/png;base64,"));
        assertTrue(qrImage.length() > 100);
        byte[] image = Base64.getDecoder().decode(qrImage.substring(qrImage.indexOf(',') + 1));
        var bitmap = new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(
                ImageIO.read(new ByteArrayInputStream(image)))));
        assertEquals(testPayload, new QRCodeReader().decode(bitmap).getText());
    }

    @Test
    @DisplayName("Nội dung rỗng hoặc null phải trả về chuỗi rỗng an toàn")
    void testGenerateEmptyPayload() {
        assertEquals("", qrCodeService.generateBase64QrCode("", 200, 200));
        assertEquals("", qrCodeService.generateBase64QrCode(null, 200, 200));
    }
}
