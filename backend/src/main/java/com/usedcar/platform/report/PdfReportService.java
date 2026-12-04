package com.usedcar.platform.report;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.usedcar.platform.common.BizException;
import com.usedcar.platform.evidence.Canonicalizer;
import com.usedcar.platform.evidence.EvidenceChainMapper;
import com.usedcar.platform.evidence.EvidenceChainRecord;
import com.usedcar.platform.inspection.InspectionItem;
import com.usedcar.platform.inspection.InspectionItemMapper;
import com.usedcar.platform.vehicle.Vehicle;
import com.usedcar.platform.vehicle.VehicleMapper;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.Hashtable;
import java.util.List;

/**
 * 报告 PDF 生成：把结构化报告渲染成可打印 PDF，并附验真二维码。
 * 二维码内容为验真页地址加报告编号，扫码可直接回到公开验真页。
 */
@Service
public class PdfReportService {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final InspectionReportMapper reportMapper;
    private final VehicleMapper vehicleMapper;
    private final InspectionItemMapper itemMapper;
    private final EvidenceChainMapper chainMapper;
    private final String verifyUrl;

    public PdfReportService(InspectionReportMapper reportMapper,
                            VehicleMapper vehicleMapper,
                            InspectionItemMapper itemMapper,
                            EvidenceChainMapper chainMapper,
                            @Value("${app.report.verify-url:http://localhost:5173/verify}") String verifyUrl) {
        this.reportMapper = reportMapper;
        this.vehicleMapper = vehicleMapper;
        this.itemMapper = itemMapper;
        this.chainMapper = chainMapper;
        this.verifyUrl = verifyUrl;
    }

    public byte[] render(String reportNo) throws IOException {
        InspectionReport report = reportMapper.selectOne(Wrappers.<InspectionReport>lambdaQuery()
                .eq(InspectionReport::getReportNo, reportNo)
                .last("limit 1"));
        if (report == null) {
            throw new BizException(404, "报告不存在");
        }
        Vehicle vehicle = vehicleMapper.selectById(report.getVehicleId());
        List<String> defects = defectLines(report);
        EvidenceChainRecord chain = chainMapper.selectOne(Wrappers.<EvidenceChainRecord>lambdaQuery()
                .eq(EvidenceChainRecord::getReportNo, reportNo)
                .last("limit 1"));

        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            PDFont font = loadFont(doc);

            int printed = 0;
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                float left = 56;
                float y = 780;

                line(cs, font, 20, left, y, "二手车检测报告");
                line(cs, font, 10, left, y - 18, "REPORT NO. " + report.getReportNo()
                        + "    版本 v" + (report.getVersion() == null ? 1 : report.getVersion()));
                cs.moveTo(left, y - 28);
                cs.lineTo(540, y - 28);
                cs.stroke();
                y -= 52;

                line(cs, font, 12, left, y, "车辆信息");
                y -= 20;
                line(cs, font, 10, left + 8, y, "车架号：" + (vehicle == null ? "-" : vehicle.getVin()));
                y -= 16;
                line(cs, font, 10, left + 8, y, "品牌型号："
                        + (vehicle == null ? "-" : vehicle.getBrand() + " " + vehicle.getModel()));
                y -= 16;
                line(cs, font, 10, left + 8, y, "表显里程："
                        + (vehicle == null || vehicle.getMileage() == null ? "-" : vehicle.getMileage() + " 公里"));
                y -= 34;

                line(cs, font, 12, left, y, "车况总评");
                y -= 22;
                line(cs, font, 16, left + 8, y, report.getTotalScore() + " 分    等级 "
                        + (report.getGrade() == null ? "-" : report.getGrade()));
                y -= 24;
                line(cs, font, 10, left + 8, y, "估价区间："
                        + money(report.getPriceLow()) + " ~ " + money(report.getPriceHigh()));
                y -= 34;

                line(cs, font, 12, left, y, "缺陷清单（共 " + defects.size() + " 项）");
                y -= 20;
                if (defects.isEmpty()) {
                    line(cs, font, 10, left + 8, y, "未发现缺陷");
                    y -= 16;
                }
                while (printed < defects.size() && y >= 310) {
                    line(cs, font, 9, left + 8, y, (printed + 1) + ". " + defects.get(printed));
                    printed++;
                    y -= 15;
                }
                if (printed < defects.size()) {
                    line(cs, font, 9, left + 8, y, "其余缺陷详见续页");
                    y -= 15;
                }
                y -= 12;

                line(cs, font, 12, left, y, "存证信息");
                y -= 20;
                line(cs, font, 9, left + 8, y, "存证序号：#" + (chain == null ? "-" : chain.getSeqNo()));
                y -= 14;
                line(cs, font, 9, left + 8, y, "数据指纹：" + (chain == null ? "-" : chain.getReportHash()));
                y -= 14;
                line(cs, font, 9, left + 8, y, "出具时间："
                        + (report.getIssuedAt() == null ? "-" : TIME_FORMAT.format(report.getIssuedAt())));

                BufferedImage qr = qrImage(verifyUrl + "?reportNo=" + report.getReportNo(), 180);
                PDImageXObject image = LosslessFactory.createFromImage(doc, qr);
                cs.drawImage(image, 400, 90, 120, 120);
                line(cs, font, 9, 400, 78, "扫码验真");

                line(cs, font, 8, left, 60, "本报告仅证明内容与出具时一致，不构成对车况的口头担保。");
            }

            while (printed < defects.size()) {
                PDPage continuation = new PDPage(PDRectangle.A4);
                doc.addPage(continuation);
                try (PDPageContentStream cs = new PDPageContentStream(doc, continuation)) {
                    line(cs, font, 14, 56, 780, "缺陷清单（续）");
                    line(cs, font, 10, 56, 758, report.getReportNo() + "    第 " + doc.getNumberOfPages() + " 页");
                    for (int y = 730; y >= 60 && printed < defects.size(); y -= 15) {
                        line(cs, font, 9, 64, y, (printed + 1) + ". " + defects.get(printed));
                        printed++;
                    }
                }
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    private List<String> defectLines(InspectionReport report) {
        if ("SUPERSEDED".equals(report.getStatus())) {
            return Canonicalizer.readDefects(report.getCanonicalJson()).stream()
                    .map(d -> defectLine(d.itemCode(), d.defectLevel(), d.deduct())).toList();
        }
        return itemMapper.selectList(Wrappers.<InspectionItem>lambdaQuery()
                        .eq(InspectionItem::getOrderId, report.getOrderId())
                        .gt(InspectionItem::getDefectLevel, 0)
                        .orderByAsc(InspectionItem::getSort)).stream()
                .map(item -> defectLine(item.getItemName(), item.getDefectLevel(), item.getDefectDeduct())).toList();
    }

    private String defectLine(String name, Integer level, Integer deduct) {
        return safe(name) + "    " + levelText(level) + "    扣 " + (deduct == null ? 0 : deduct) + " 分";
    }

    private PDFont loadFont(PDDocument doc) {
        String[] candidates = {
                "C:/Windows/Fonts/simhei.ttf",
                "C:/Windows/Fonts/msyh.ttf",
                "C:/Windows/Fonts/simkai.ttf"
        };
        for (String path : candidates) {
            File file = new File(path);
            if (!file.exists()) {
                continue;
            }
            try {
                return PDType0Font.load(doc, file);
            } catch (Exception ignored) {
                // 字体加载失败则尝试下一个
            }
        }
        return PDType1Font.HELVETICA;
    }

    private void line(PDPageContentStream cs, PDFont font, float size,
                      float x, float y, String text) throws IOException {
        cs.beginText();
        cs.setFont(font, size);
        cs.newLineAtOffset(x, y);
        cs.showText(text == null ? "" : text);
        cs.endText();
    }

    private BufferedImage qrImage(String content, int size) throws IOException {
        try {
            Hashtable<EncodeHintType, Object> hints = new Hashtable<>();
            hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            hints.put(EncodeHintType.MARGIN, 1);
            BitMatrix matrix = new QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints);
            return MatrixToImageWriter.toBufferedImage(matrix);
        } catch (Exception e) {
            throw new IOException("二维码生成失败", e);
        }
    }

    private String money(Long fen) {
        if (fen == null) {
            return "-";
        }
        return String.format("%.2f 万", fen / 100.0 / 10000.0);
    }

    private String levelText(Integer level) {
        if (level == null) {
            return "未知";
        }
        switch (level) {
            case 1: return "轻微";
            case 2: return "一般";
            case 3: return "严重";
            default: return "未知";
        }
    }

    private String safe(String value) {
        return value == null ? "-" : value;
    }
}