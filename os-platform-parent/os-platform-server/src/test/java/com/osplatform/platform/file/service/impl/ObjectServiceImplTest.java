package com.osplatform.platform.file.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.osplatform.platform.common.BizException;
import com.osplatform.platform.common.ErrorCode;
import com.osplatform.platform.framework.config.OsProperties;
import com.osplatform.platform.file.entity.OsObject;
import com.osplatform.platform.file.mapper.ObjectMapper;
import com.osplatform.platform.framework.infra.storage.MinioGateway;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 对象层：引用计数递减与物理回收（只删对象、保留记录、单条失败不中断）。
 *
 * @author os-platform
 */
@SuppressWarnings({"unchecked", "rawtypes"})
class ObjectServiceImplTest {

    private ObjectMapper mapper;

    private MinioGateway minioGateway;

    private ObjectServiceImpl objectService;

    @BeforeEach
    void setUp() {
        mapper = mock(ObjectMapper.class);
        minioGateway = mock(MinioGateway.class);
        objectService = new ObjectServiceImpl(new OsProperties(), minioGateway);
        ReflectionTestUtils.setField(objectService, "baseMapper", mapper);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "unit-test"),
                OsObject.class);
    }

    @Test
    void purgeReclaimedRemovesObjectAndMarksReclaimed() {
        OsObject object = object(1L, "1/aa/f1");
        when(mapper.findReclaimable(any(), anyInt())).thenReturn(List.of(object));
        when(mapper.update(any(), any())).thenReturn(1);

        int purged = objectService.purgeReclaimed();

        assertThat(purged).isEqualTo(1);
        verify(minioGateway).remove(anyString(), eq("1/aa/f1"));
        verify(mapper).update(any(), any());
    }

    @Test
    void purgeReclaimedContinuesWhenMinioFails() {
        when(mapper.findReclaimable(any(), anyInt())).thenReturn(List.of(object(1L, "1/aa/f1")));
        doThrow(new BizException(ErrorCode.MINIO_UNAVAILABLE)).when(minioGateway)
                .remove(anyString(), anyString());

        int purged = objectService.purgeReclaimed();

        assertThat(purged).isZero();
        verify(mapper, never()).update(any(), any());
    }

    @Test
    void purgeReclaimedKeepsObjectWhenConditionalUpdateLoses() {
        when(mapper.findReclaimable(any(), anyInt())).thenReturn(List.of(object(1L, "1/aa/f1")));
        when(mapper.update(any(), any())).thenReturn(0);

        int purged = objectService.purgeReclaimed();

        assertThat(purged).isZero();
    }

    @Test
    void decrementRefCountIsSilentWhenCounterAlreadyZero() {
        when(mapper.update(any(), any())).thenReturn(0);

        objectService.decrementRefCount("os-platform", "1/aa/f1");

        verify(mapper).update(any(), any());
    }

    @Test
    void incrementRefCountRejectsMissingObject() {
        when(mapper.update(any(), any())).thenReturn(0);

        assertThatThrownBy(() -> objectService.incrementRefCount("os-platform", "1/aa/f1"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.INTERNAL_ERROR);
    }

    @Test
    void purgeIfUnreferencedRemovesObjectWhenCountIsZero() {
        when(mapper.selectOne(any())).thenReturn(object(1L, "1/aa/f1"));
        when(mapper.update(any(), any())).thenReturn(1);

        objectService.purgeIfUnreferenced("os-platform", "1/aa/f1");

        verify(minioGateway).remove("os-platform", "1/aa/f1");
    }

    @Test
    void purgeIfUnreferencedSkipsWhenStillReferenced() {
        when(mapper.selectOne(any())).thenReturn(null);

        objectService.purgeIfUnreferenced("os-platform", "1/aa/f1");

        verify(minioGateway, never()).remove(anyString(), anyString());
    }

    private OsObject object(Long id, String objectKey) {
        OsObject object = new OsObject();
        object.setId(id);
        object.setObjectKey(objectKey);
        object.setBucket("os-platform");
        object.setRefCount(0);
        object.setStatus(1);
        return object;
    }
}
