package com.jscm.yxtyg.controller;

import com.jscm.yxtyg.common.Result;
import com.jscm.yxtyg.exception.InvalidFileTypeException;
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

    // TODO: 接入认证后，此处需校验当前登录用户并传入 Service 作为 create_by；
    //       生产环境应限制只有具备「需求管理」权限的用户才能调用导入接口。

    /**
     * 下载需求信息导入模板。
     * 模板文件由 {@code com.jscm.yxtyg.util.RequirementTemplateGenerator} 生成，
     * 修改表头或示例数据后请重新运行该生成器。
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
        try {
            // TODO: 当前系统无认证上下文，临时使用 system；接入登录后替换为实际导入人
            RequirementImportResultVO result = requirementService.importExcel(file, "system");
            if (Boolean.FALSE.equals(result.getSuccess())) {
                return Result.success("导入失败，请修正后重新上传", result);
            }
            return Result.success("导入成功", result);
        } catch (InvalidFileTypeException e) {
            log.warn("文件类型错误：{}", file.getOriginalFilename());
            return Result.error("仅支持 .xlsx 和 .xls 文件");
        } catch (Exception e) {
            log.error("批量导入需求信息异常", e);
            return Result.error("导入失败，请稍后重试");
        }
    }
}
