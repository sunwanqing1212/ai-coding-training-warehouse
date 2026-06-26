package com.jscm.yxtyg.controller;

import com.jscm.yxtyg.common.Result;
import com.jscm.yxtyg.service.RequirementService;
import com.jscm.yxtyg.vo.RequirementImportResultVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * 需求信息控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/requirement")
public class RequirementController {

    @Autowired
    private RequirementService requirementService;

    /**
     * 下载需求信息导入模板
     */
    @GetMapping("/template")
    public void downloadTemplate(HttpServletResponse response) {
        log.info("下载需求信息导入模板");
        ClassPathResource resource = new ClassPathResource("template/requirement_import_template.xlsx");
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        try (InputStream inputStream = resource.getInputStream()) {
            String fileName = URLEncoder.encode("requirement_import_template.xlsx", StandardCharsets.UTF_8.name()).replaceAll("\\+", "%20");
            response.setHeader("Content-Disposition", "attachment; filename=" + fileName);
            byte[] buffer = new byte[1024];
            int len;
            while ((len = inputStream.read(buffer)) > 0) {
                response.getOutputStream().write(buffer, 0, len);
            }
            response.getOutputStream().flush();
        } catch (IOException e) {
            log.error("下载需求信息导入模板失败", e);
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        }
    }

    /**
     * 批量导入需求信息
     */
    @PostMapping("/import")
    public Result<RequirementImportResultVO> importExcel(@RequestParam("file") MultipartFile file) {
        log.info("批量导入需求信息，文件名：{}", file.getOriginalFilename());
        RequirementImportResultVO result = requirementService.importExcel(file);
        if (Boolean.FALSE.equals(result.getSuccess())) {
            // 文件类型错误按规范返回 Result.error
            boolean isFileTypeError = result.getFailures().stream()
                    .anyMatch(failure -> "仅支持 .xlsx 和 .xls 文件".equals(failure.getReason()));
            if (isFileTypeError) {
                return Result.error("仅支持 .xlsx 和 .xls 文件");
            }
            return Result.success("导入失败，请修正后重新上传", result);
        }
        return Result.success("导入成功", result);
    }
}
