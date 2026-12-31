package com.stack.textextract.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.stack.auth.entity.StackUserEntity;
import com.stack.auth.security.StackUserDetails;
import com.stack.common.BusinessException;
import com.stack.textextract.dto.TextExtractFileItem;
import com.stack.textextract.dto.TextExtractFileUploaded;
import com.stack.textextract.entity.TextExtractFileEntity;
import com.stack.textextract.mapper.TextExtractFileMapper;
import org.assertj.core.api.ThrowableAssert;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TextExtractFileServiceTest {

    private static final String USER_ID = "100000000000000001";

    @TempDir
    Path tempDir;

    private TextExtractFileMapper mapper;
    private TextExtractFileService service;

    @BeforeAll
    static void initTableInfo() {
        // 纯单测无 Spring 上下文，手动初始化 MyBatis Plus 的实体元数据缓存
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""), TextExtractFileEntity.class);
    }

    @BeforeEach
    void setUp() {
        mapper = mock(TextExtractFileMapper.class);
        // 1 MB 上限，便于构造超限文件
        service = new TextExtractFileService(mapper, tempDir.toString(), 1);
        StackUserEntity user = new StackUserEntity();
        user.setId(USER_ID);
        user.setEmpNo("0000001");
        user.setName("测试用户");
        user.setPasswordHash("hash");
        user.setStatus("ACTIVE");
        user.setPasswordVersion(1);
        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                new StackUserDetails(user), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldRejectUnsupportedExtension() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "note.txt", "text/plain", "hello".getBytes(StandardCharsets.UTF_8));
        assertBusinessCode(() -> service.upload(file), 40010);
    }

    @Test
    void shouldRejectOversizedFile() {
        byte[] content = new byte[1024 * 1024 + 1];
        MockMultipartFile file = new MockMultipartFile(
                "file", "big.xlsx", "application/octet-stream", content);
        assertBusinessCode(() -> service.upload(file), 40011);
    }

    @Test
    void shouldRejectPathSeparatorInFileName() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "..\\evil.docx", "application/octet-stream", "hello".getBytes(StandardCharsets.UTF_8));
        assertBusinessCode(() -> service.upload(file), 40012);
    }

    @Test
    void shouldStoreFileUnderUserDirectoryAndInsertMetadata() throws Exception {
        when(mapper.insert(any(TextExtractFileEntity.class))).thenReturn(1);
        MockMultipartFile file = new MockMultipartFile(
                "file", "报告.docx", "application/octet-stream", "hello".getBytes(StandardCharsets.UTF_8));

        TextExtractFileUploaded uploaded = service.upload(file);

        assertThat(uploaded.fileName()).isEqualTo("报告.docx");
        assertThat(uploaded.originalName()).isEqualTo("报告.docx");
        assertThat(uploaded.fileSize()).isEqualTo(5L);
        assertThat(uploaded.fileType()).isEqualTo("word");
        assertThat(Files.exists(tempDir.resolve(USER_ID).resolve("报告.docx"))).isTrue();

        ArgumentCaptor<TextExtractFileEntity> captor = ArgumentCaptor.forClass(TextExtractFileEntity.class);
        verify(mapper).insert(captor.capture());
        TextExtractFileEntity saved = captor.getValue();
        assertThat(saved.getUserId()).isEqualTo(USER_ID);
        assertThat(saved.getOriginalName()).isEqualTo("报告.docx");
        assertThat(saved.getFileType()).isEqualTo("word");
        assertThat(saved.getFileSize()).isEqualTo(5L);
    }

    @Test
    void shouldAppendTimestampWhenSameFileNameUploadedAgain() {
        when(mapper.insert(any(TextExtractFileEntity.class))).thenReturn(1);
        byte[] content = "hello".getBytes(StandardCharsets.UTF_8);

        TextExtractFileUploaded first = service.upload(new MockMultipartFile(
                "file", "data.xlsx", "application/octet-stream", content));
        TextExtractFileUploaded second = service.upload(new MockMultipartFile(
                "file", "data.xlsx", "application/octet-stream", content));

        assertThat(first.fileName()).isEqualTo("data.xlsx");
        assertThat(second.fileName()).matches("data_\\d+\\.xlsx");
        assertThat(second.fileType()).isEqualTo("excel");
    }

    @Test
    void shouldRemovePhysicalFileWhenMetadataInsertFails() throws Exception {
        when(mapper.insert(any(TextExtractFileEntity.class))).thenThrow(new RuntimeException("db down"));
        MockMultipartFile file = new MockMultipartFile(
                "file", "a.docx", "application/octet-stream", "hello".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> service.upload(file)).isInstanceOf(RuntimeException.class);

        Path userDir = tempDir.resolve(USER_ID);
        if (Files.exists(userDir)) {
            try (Stream<Path> files = Files.list(userDir)) {
                assertThat(files).isEmpty();
            }
        }
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void shouldListOnlyCurrentUserFiles() {
        TextExtractFileEntity entity = metadata("a.docx");
        when(mapper.selectList(any())).thenReturn(List.of(entity));

        List<TextExtractFileItem> items = service.list();

        assertThat(items).hasSize(1);
        assertThat(items.get(0).fileName()).isEqualTo("a.docx");
        assertThat(items.get(0).fileType()).isEqualTo("word");
        ArgumentCaptor<LambdaQueryWrapper<TextExtractFileEntity>> captor =
                ArgumentCaptor.forClass((Class) LambdaQueryWrapper.class);
        verify(mapper).selectList(captor.capture());
        // MP 3.5.9 在生成 SQL 片段时才填充参数表
        captor.getValue().getSqlSegment();
        assertThat(captor.getValue().getParamNameValuePairs().values()).contains(USER_ID);
    }

    @Test
    void shouldLoadOwnFileContent() throws Exception {
        Path userDir = Files.createDirectories(tempDir.resolve(USER_ID));
        Files.writeString(userDir.resolve("a.docx"), "content");
        when(mapper.selectOne(any())).thenReturn(metadata("a.docx"));

        byte[] bytes = service.loadContent("a.docx");

        assertThat(new String(bytes, StandardCharsets.UTF_8)).isEqualTo("content");
    }

    @Test
    void shouldRejectPathTraversalWhenLoadingContent() {
        when(mapper.selectOne(any())).thenReturn(metadata("../other/secret.docx"));
        assertBusinessCode(() -> service.loadContent("../other/secret.docx"), 40410);
    }

    @Test
    void shouldRejectMissingMetadata() {
        when(mapper.selectOne(any())).thenReturn(null);
        assertBusinessCode(() -> service.loadContent("a.docx"), 40410);
    }

    @Test
    void shouldDeleteFileAndMetadata() throws Exception {
        Path userDir = Files.createDirectories(tempDir.resolve(USER_ID));
        Path physical = Files.writeString(userDir.resolve("a.docx"), "x");
        when(mapper.selectOne(any())).thenReturn(metadata("a.docx"));
        when(mapper.delete(any())).thenReturn(1);

        String result = service.delete("a.docx");

        assertThat(result).isEqualTo("删除成功");
        assertThat(Files.exists(physical)).isFalse();
        verify(mapper).delete(any());
    }

    @Test
    void shouldDeleteMetadataWhenPhysicalFileMissing() {
        when(mapper.selectOne(any())).thenReturn(metadata("gone.docx"));
        when(mapper.delete(any())).thenReturn(1);

        String result = service.delete("gone.docx");

        assertThat(result).isEqualTo("删除成功");
        verify(mapper).delete(any());
    }

    private static TextExtractFileEntity metadata(String fileName) {
        TextExtractFileEntity entity = new TextExtractFileEntity();
        entity.setId("200000000000000001");
        entity.setUserId(USER_ID);
        entity.setFileName(fileName);
        entity.setOriginalName(fileName);
        entity.setFileSize(1L);
        entity.setFileType("word");
        entity.setCreateTime(LocalDateTime.of(2026, 12, 31, 10, 0));
        return entity;
    }

    private static void assertBusinessCode(ThrowableAssert.ThrowingCallable callable, int code) {
        assertThatThrownBy(callable)
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("code", code);
    }
}
