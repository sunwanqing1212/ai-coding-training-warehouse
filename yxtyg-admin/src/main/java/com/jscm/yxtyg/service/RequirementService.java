package com.jscm.yxtyg.service;

import com.jscm.yxtyg.vo.RequirementImportResultVO;
import org.springframework.web.multipart.MultipartFile;

/**
 * 需求信息 Service 接口
 */
public interface RequirementService {

    /**
     * 批量导入需求信息
     *
     * @param file     Excel 文件
     * @param createBy 导入人
     * @return 导入结果
     */
    RequirementImportResultVO importExcel(MultipartFile file, String createBy);
}
