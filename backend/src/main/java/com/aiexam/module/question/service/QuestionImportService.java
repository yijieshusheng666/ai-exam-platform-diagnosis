package com.aiexam.module.question.service;

import com.aiexam.common.BizException;
import com.aiexam.common.enums.Difficulty;
import com.aiexam.common.enums.QuestionType;
import com.aiexam.module.kp.entity.KnowledgePoint;
import com.aiexam.module.kp.mapper.KnowledgePointMapper;
import com.aiexam.module.question.dto.ImportResult;
import com.aiexam.module.question.dto.QuestionSaveRequest;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * FR-01-04 批量导入：按模板批量导入题目，导入前校验并预览。
 * 逐行校验，错误数据不入库并逐行提示原因（AC-03）。
 */
@Service
public class QuestionImportService {

    private static final String[] HEADERS = {
            "题型", "题干", "选项A", "选项B", "选项C", "选项D", "选项E", "选项F",
            "标准答案", "解析", "评分要点", "难度", "认知层次", "来源", "区分度",
            "知识点编码", "主知识点编码"
    };

    private static final String[] SAMPLE_ROW = {
            "多选", "下列函数中，周期为 2π 的有（  ）", "sin x", "cos x", "sin 2x", "tan x", "", "",
            "A,B", "sin x 与 cos x 的最小正周期均为 2π。", "", "中等", "理解", "人教A版必修一", "0.45",
            "MATH-FUNC-TRIG|MATH-FUNC-TRIG-PERIOD", "MATH-FUNC-TRIG"
    };

    private static final Map<String, String> TYPE_ALIASES = new LinkedHashMap<>();

    static {
        TYPE_ALIASES.put("单选", "SINGLE");
        TYPE_ALIASES.put("单选题", "SINGLE");
        TYPE_ALIASES.put("SINGLE", "SINGLE");
        TYPE_ALIASES.put("多选", "MULTI");
        TYPE_ALIASES.put("多选题", "MULTI");
        TYPE_ALIASES.put("MULTI", "MULTI");
        TYPE_ALIASES.put("判断", "JUDGE");
        TYPE_ALIASES.put("判断题", "JUDGE");
        TYPE_ALIASES.put("JUDGE", "JUDGE");
        TYPE_ALIASES.put("填空", "BLANK");
        TYPE_ALIASES.put("填空题", "BLANK");
        TYPE_ALIASES.put("BLANK", "BLANK");
        TYPE_ALIASES.put("简答", "SHORT");
        TYPE_ALIASES.put("简答题", "SHORT");
        TYPE_ALIASES.put("SHORT", "SHORT");
    }

    private static final Map<String, Integer> DIFFICULTY_ALIASES = new LinkedHashMap<>();

    static {
        DIFFICULTY_ALIASES.put("容易", 1);
        DIFFICULTY_ALIASES.put("较易", 2);
        DIFFICULTY_ALIASES.put("中等", 3);
        DIFFICULTY_ALIASES.put("较难", 4);
        DIFFICULTY_ALIASES.put("困难", 5);
    }

    private final QuestionService questionService;
    private final KnowledgePointMapper knowledgePointMapper;

    public QuestionImportService(QuestionService questionService,
                                 KnowledgePointMapper knowledgePointMapper) {
        this.questionService = questionService;
        this.knowledgePointMapper = knowledgePointMapper;
    }

    /**
     * 导入 Excel。逐行校验，单行失败不影响其他行入库。
     *
     * 本方法刻意不加事务：每行通过 questionService.create() 各自开启独立事务，
     * 某行校验失败只会回滚该行，其余行正常入库（AC-03 要求逐行提示错误原因）。
     */
    public ImportResult importExcel(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BizException("请选择导入文件");
        }
        ImportResult result = new ImportResult();
        try (InputStream in = file.getInputStream(); Workbook wb = WorkbookFactory.create(in)) {
            Sheet sheet = wb.getSheetAt(0);
            if (sheet == null) {
                throw new BizException("文件中没有工作表");
            }
            DataFormatter formatter = new DataFormatter();

            Map<String, Long> kpByCode = loadKpCodeMap();
            int lastRow = sheet.getLastRowNum();
            int total = 0;

            for (int r = 1; r <= lastRow; r++) {
                Row row = sheet.getRow(r);
                if (row == null || isBlankRow(row, formatter)) {
                    continue;
                }
                total++;
                int excelRowNo = r + 1;
                try {
                    QuestionSaveRequest req = parseRow(row, formatter, kpByCode);
                    questionService.create(req);
                    result.setSuccessCount(result.getSuccessCount() + 1);
                } catch (BizException e) {
                    result.getErrors().add(new ImportResult.RowError(excelRowNo, e.getMessage()));
                } catch (Exception e) {
                    result.getErrors().add(new ImportResult.RowError(excelRowNo, "解析失败: " + e.getMessage()));
                }
            }
            result.setTotal(total);
            result.setFailCount(result.getErrors().size());
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException("导入文件读取失败: " + e.getMessage());
        }
        return result;
    }

    private Map<String, Long> loadKpCodeMap() {
        Map<String, Long> map = new LinkedHashMap<>();
        for (KnowledgePoint kp : knowledgePointMapper.selectList(null)) {
            map.put(kp.getCode(), kp.getId());
        }
        return map;
    }

    private boolean isBlankRow(Row row, DataFormatter f) {
        for (int c = 0; c < HEADERS.length; c++) {
            if (!cell(row, c, f).isBlank()) {
                return false;
            }
        }
        return true;
    }

    private QuestionSaveRequest parseRow(Row row, DataFormatter f, Map<String, Long> kpByCode) {
        QuestionSaveRequest req = new QuestionSaveRequest();

        String rawType = cell(row, 0, f).trim();
        String type = TYPE_ALIASES.get(rawType.toUpperCase());
        if (type == null) {
            type = TYPE_ALIASES.get(rawType);
        }
        if (type == null) {
            throw new BizException("题型无法识别: " + rawType);
        }
        req.setType(type);

        String stem = cell(row, 1, f);
        if (stem.isBlank()) {
            throw new BizException("题干不能为空");
        }
        req.setStem(stem);

        // 选项 A-F
        List<QuestionSaveRequest.Option> options = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            String content = cell(row, 2 + i, f);
            if (!content.isBlank()) {
                QuestionSaveRequest.Option opt = new QuestionSaveRequest.Option();
                opt.setKey(String.valueOf((char) ('A' + i)));
                opt.setContent(content);
                options.add(opt);
            }
        }
        if (QuestionType.of(type).requiresOptions()) {
            if (options.size() < 2) {
                throw new BizException("客观题至少需要两个选项");
            }
            req.setOptions(options);
        } else if (!options.isEmpty()) {
            req.setOptions(options);
        }
        // 判断题未填选项时使用系统默认的 T/F 选项

        String rawAnswer = cell(row, 8, f);
        if (rawAnswer.isBlank()) {
            throw new BizException("标准答案不能为空");
        }
        req.setAnswer(parseAnswer(type, rawAnswer));

        req.setAnalysis(blankToNull(cell(row, 9, f)));

        // 评分要点：要点1:5|要点2:5
        String rawPoints = cell(row, 10, f);
        if (!rawPoints.isBlank()) {
            req.setScoringPoints(parseScoringPoints(rawPoints));
        }

        String rawDifficulty = cell(row, 11, f).trim();
        Integer difficulty = DIFFICULTY_ALIASES.get(rawDifficulty);
        if (difficulty == null) {
            try {
                difficulty = Integer.parseInt(rawDifficulty);
            } catch (NumberFormatException e) {
                throw new BizException("难度无法识别: " + rawDifficulty);
            }
        }
        try {
            Difficulty.of(difficulty);
        } catch (IllegalArgumentException e) {
            throw new BizException(e.getMessage());
        }
        req.setDifficulty(difficulty);

        req.setCognitiveLevel(blankToNull(cell(row, 12, f)));
        req.setSource(blankToNull(cell(row, 13, f)));

        String rawDisc = cell(row, 14, f).trim();
        if (!rawDisc.isBlank()) {
            try {
                req.setDiscrimination(new BigDecimal(rawDisc));
            } catch (NumberFormatException e) {
                throw new BizException("区分度必须为数字: " + rawDisc);
            }
        }

        // 知识点编码：多个用 | 分隔
        String rawKps = cell(row, 15, f).trim();
        if (rawKps.isBlank()) {
            throw new BizException("知识点编码不能为空");
        }
        List<Long> kpIds = new ArrayList<>();
        for (String code : rawKps.split("\\|")) {
            String c = code.trim();
            if (c.isEmpty()) {
                continue;
            }
            Long id = kpByCode.get(c);
            if (id == null) {
                throw new BizException("知识点编码不存在: " + c);
            }
            kpIds.add(id);
        }
        if (kpIds.isEmpty()) {
            throw new BizException("知识点编码不能为空");
        }
        req.setKpIds(kpIds);

        String rawPrimary = cell(row, 16, f).trim();
        Long primaryId = rawPrimary.isBlank() ? kpIds.get(0) : kpByCode.get(rawPrimary);
        if (primaryId == null) {
            throw new BizException("主知识点编码不存在: " + rawPrimary);
        }
        if (!kpIds.contains(primaryId)) {
            throw new BizException("主知识点必须包含在知识点编码中");
        }
        req.setPrimaryKpId(primaryId);

        return req;
    }

    private Object parseAnswer(String type, String raw) {
        String v = raw.trim();
        return switch (QuestionType.of(type)) {
            case SINGLE -> v;
            case JUDGE -> {
                if (v.equals("正确") || v.equalsIgnoreCase("TRUE") || v.equalsIgnoreCase("T")
                        || v.equals("对")) {
                    yield "T";
                }
                if (v.equals("错误") || v.equalsIgnoreCase("FALSE") || v.equalsIgnoreCase("F")
                        || v.equals("错")) {
                    yield "F";
                }
                throw new BizException("判断题答案需为 T/F 或 正确/错误，实际: " + v);
            }
            case MULTI -> {
                List<String> list = new ArrayList<>();
                for (String p : v.split("[,，、]")) {
                    if (!p.isBlank()) {
                        list.add(p.trim().toUpperCase());
                    }
                }
                if (list.isEmpty()) {
                    throw new BizException("多选题答案不能为空");
                }
                yield list;
            }
            case BLANK -> {
                List<String> list = new ArrayList<>();
                for (String p : v.split("\\|")) {
                    if (!p.isBlank()) {
                        list.add(p.trim());
                    }
                }
                if (list.isEmpty()) {
                    throw new BizException("填空题答案不能为空");
                }
                yield list;
            }
            case SHORT -> v;
        };
    }

    private List<QuestionSaveRequest.ScoringPoint> parseScoringPoints(String raw) {
        List<QuestionSaveRequest.ScoringPoint> points = new ArrayList<>();
        for (String seg : raw.split("\\|")) {
            String s = seg.trim();
            if (s.isEmpty()) {
                continue;
            }
            int idx = s.lastIndexOf(':');
            if (idx <= 0 || idx == s.length() - 1) {
                throw new BizException("评分要点格式应为「要点:分值」，实际: " + s);
            }
            QuestionSaveRequest.ScoringPoint p = new QuestionSaveRequest.ScoringPoint();
            p.setPoint(s.substring(0, idx).trim());
            try {
                p.setScore(Integer.parseInt(s.substring(idx + 1).trim()));
            } catch (NumberFormatException e) {
                throw new BizException("评分要点分值必须为整数: " + s);
            }
            points.add(p);
        }
        if (points.isEmpty()) {
            throw new BizException("评分要点格式不正确");
        }
        return points;
    }

    private String cell(Row row, int col, DataFormatter f) {
        Cell c = row.getCell(col);
        if (c == null || c.getCellType() == CellType.BLANK) {
            return "";
        }
        return f.formatCellValue(c).trim();
    }

    private String blankToNull(String v) {
        return v == null || v.isBlank() ? null : v;
    }

    /** 生成导入模板。 */
    public byte[] buildTemplate() {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("题目导入");
            Row header = sheet.createRow(0);
            for (int i = 0; i < HEADERS.length; i++) {
                header.createCell(i).setCellValue(HEADERS[i]);
                sheet.setColumnWidth(i, 5000);
            }
            Row sample = sheet.createRow(1);
            for (int i = 0; i < SAMPLE_ROW.length; i++) {
                sample.createCell(i).setCellValue(SAMPLE_ROW[i]);
            }
            wb.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new BizException("模板生成失败: " + e.getMessage());
        }
    }

    /** 供文档说明使用的列定义。 */
    public static List<String> templateHeaders() {
        return Arrays.asList(HEADERS);
    }
}
