package com.duan.clouddrive.service.impl;

import com.duan.clouddrive.common.BusinessException;
import com.duan.clouddrive.common.ResultCode;
import com.duan.clouddrive.config.AppProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UploadPolicyTest {

    private final UploadPolicy policy = new UploadPolicy(new AppProperties());

    @Test
    @DisplayName("拒绝 .sh/.exe 可执行扩展名")
    void rejectsExecutableExtensions() {
        for (String name : new String[]{"evil.sh", "evil.exe"}) {
            assertThatThrownBy(() -> policy.validate(name, "application/octet-stream"))
                    .isInstanceOfSatisfying(BusinessException.class,
                            error -> assertThat(error.getResultCode()).isEqualTo(ResultCode.PARAM_ERROR));
        }
    }

    @Test
    @DisplayName("拒绝白名单扩展名对应的非法 MIME")
    void rejectsDisallowedMime() {
        assertThatThrownBy(() -> policy.validate("a.txt", "application/x-msdownload"))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getResultCode()).isEqualTo(ResultCode.PARAM_ERROR));
    }

    @Test
    @DisplayName("扩展名与 MIME 大小写归一，支持 charset 参数")
    void acceptsWhitelistedTypes() {
        assertThatCode(() -> policy.validate("REPORT.TXT", "text/plain; charset=UTF-8")).doesNotThrowAnyException();
        assertThatCode(() -> policy.validate("archive.zip", "application/octet-stream")).doesNotThrowAnyException();
    }
}
