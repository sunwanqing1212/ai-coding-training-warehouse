package com.jscm.yxtyg.util;

import com.jscm.yxtyg.dto.RequirementImportDTO;
import com.jscm.yxtyg.vo.RequirementImportFailureVO;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 需求信息导入校验器
 */
public class RequirementImportValidator {

    public static List<RequirementImportFailureVO> validate(RequirementImportDTO dto, int rowIndex) {
        List<RequirementImportFailureVO> failures = new ArrayList<>();

        // 需求名称
        if (!StringUtils.hasText(dto.getRequirementName())) {
            failures.add(buildFailure(rowIndex, "需求名称", "不能为空"));
        } else if (dto.getRequirementName().length() > 200) {
            failures.add(buildFailure(rowIndex, "需求名称", "长度不能超过200字"));
        }

        // 产品经理
        if (!StringUtils.hasText(dto.getProductManager())) {
            failures.add(buildFailure(rowIndex, "产品经理", "不能为空"));
        } else if (dto.getProductManager().length() > 100) {
            failures.add(buildFailure(rowIndex, "产品经理", "长度不能超过100字"));
        }

        // 归属系统
        if (!StringUtils.hasText(dto.getBelongSystem())) {
            failures.add(buildFailure(rowIndex, "归属系统", "不能为空"));
        } else if (dto.getBelongSystem().length() > 100) {
            failures.add(buildFailure(rowIndex, "归属系统", "长度不能超过100字"));
        }

        // 初核工作量
        parsePositiveDecimal(dto.getInitialWorkload(), "初核工作量（人天）", failures, rowIndex, new BigDecimal("99999999.99"));

        // 初核金额
        parsePositiveDecimal(dto.getInitialAmount(), "初核金额（元）", failures, rowIndex, new BigDecimal("9999999999.99"));

        // 备注
        if (StringUtils.hasText(dto.getRemark()) && dto.getRemark().length() > 500) {
            failures.add(buildFailure(rowIndex, "备注", "长度不能超过500字"));
        }

        return failures;
    }

    private static BigDecimal parsePositiveDecimal(String value, String fieldName,
                                                    List<RequirementImportFailureVO> failures, int rowIndex,
                                                    BigDecimal maxValue) {
        if (!StringUtils.hasText(value)) {
            failures.add(buildFailure(rowIndex, fieldName, "不能为空"));
            return null;
        }
        try {
            BigDecimal decimal = new BigDecimal(value.trim());
            if (decimal.compareTo(BigDecimal.ZERO) <= 0) {
                failures.add(buildFailure(rowIndex, fieldName, "必须大于0"));
                return null;
            }
            // 最多 2 位小数
            if (decimal.scale() > 2) {
                failures.add(buildFailure(rowIndex, fieldName, "最多保留2位小数"));
                return null;
            }
            // 数值上限校验
            if (decimal.compareTo(maxValue) > 0) {
                failures.add(buildFailure(rowIndex, fieldName, "数值超出允许范围"));
                return null;
            }
            return decimal;
        } catch (NumberFormatException e) {
            failures.add(buildFailure(rowIndex, fieldName, "必须是有效的数字"));
            return null;
        }
    }

    private static RequirementImportFailureVO buildFailure(int rowIndex, String field, String reason) {
        RequirementImportFailureVO failure = new RequirementImportFailureVO();
        failure.setRowIndex(rowIndex);
        failure.setField(field);
        failure.setReason(reason);
        return failure;
    }
}
