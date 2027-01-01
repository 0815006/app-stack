package com.stack.xmind.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stack.auth.entity.StackUserEntity;
import com.stack.auth.security.StackUserDetails;
import com.stack.common.BusinessException;
import com.stack.xmind.dto.XmindFileSaved;
import com.stack.xmind.entity.XmindFileEntity;
import com.stack.xmind.mapper.XmindFileMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class XmindFileServiceTest {

    @TempDir
    Path storageRoot;

    private XmindFileMapper mapper;
    private ObjectMapper objectMapper;
    private XmindFileService service;

    @BeforeEach
    void setUp() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), "xmind-test"), XmindFileEntity.class);
        mapper = mock(XmindFileMapper.class);
        objectMapper = new ObjectMapper();
        service = new XmindFileService(mapper, objectMapper, storageRoot.toString(), 20);
        authenticate("user-1");
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldUploadValidXmindAndAvoidNameConflict() throws Exception {
        Files.createDirectories(storageRoot.resolve("user-1"));
        Files.write(storageRoot.resolve("user-1").resolve("方案.xmind"), new byte[]{1});
        when(mapper.insert(any(XmindFileEntity.class))).thenReturn(1);

        XmindFileSaved saved = service.upload(new MockMultipartFile(
                "file", "方案.xmind", "application/octet-stream", validXmind("原根节点")));

        assertThat(saved.fileName()).startsWith("方案_").endsWith(".xmind");
        assertThat(saved.originalName()).isEqualTo("方案.xmind");
        assertThat(saved.fileSize()).isPositive();
        assertThat(Files.readAllBytes(storageRoot.resolve("user-1").resolve(saved.fileName())))
                .isEqualTo(validXmind("原根节点"));
        ArgumentCaptor<XmindFileEntity> entity = ArgumentCaptor.forClass(XmindFileEntity.class);
        verify(mapper).insert(entity.capture());
        assertThat(entity.getValue().getUserId()).isEqualTo("user-1");
    }

    @Test
    void shouldAcceptAndKeepLegacyXmind() throws Exception {
        when(mapper.insert(any(XmindFileEntity.class))).thenReturn(1);
        byte[] legacyContent = validLegacyXmind("""
                <xmap-content xmlns="urn:xmind:xmap:xmlns:content:2.0" version="2.0">
                  <sheet id="sheet-1">
                    <title>旧版画布</title>
                    <topic id="root-1"><title>旧版根节点</title></topic>
                  </sheet>
                </xmap-content>
                """);

        XmindFileSaved saved = service.upload(new MockMultipartFile(
                "file", "旧版方案.xmind", "application/octet-stream", legacyContent));

        assertThat(Files.readAllBytes(storageRoot.resolve("user-1").resolve(saved.fileName())))
                .isEqualTo(legacyContent);
    }

    @Test
    void shouldRejectLegacyXmindWithDoctype() throws Exception {
        byte[] content = validLegacyXmind("""
                <!DOCTYPE xmap-content [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
                <xmap-content>
                  <sheet><topic><title>&xxe;</title></topic></sheet>
                </xmap-content>
                """);

        assertThatThrownBy(() -> service.upload(new MockMultipartFile(
                "file", "恶意.xmind", "application/octet-stream", content)))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo(XmindFileService.CODE_INVALID_XMIND);
    }

    @Test
    void shouldRejectMalformedOrIncompleteLegacyXmind() throws Exception {
        List<byte[]> invalidFiles = List.of(
                validLegacyXmind("<xmap-content><sheet>"),
                validLegacyXmind("<other-root><sheet><topic /></sheet></other-root>"),
                validLegacyXmind("<xmap-content><sheet /></xmap-content>"),
                validLegacyXmind("<xmap-content><topic /></xmap-content>"));

        for (byte[] content : invalidFiles) {
            assertThatThrownBy(() -> service.upload(new MockMultipartFile(
                    "file", "无效旧版.xmind", "application/octet-stream", content)))
                    .isInstanceOf(BusinessException.class)
                    .extracting("code")
                    .isEqualTo(XmindFileService.CODE_INVALID_XMIND);
        }
    }

    @Test
    void shouldRejectInvalidUploadBeforeWritingFile() {
        assertThatThrownBy(() -> service.upload(new MockMultipartFile(
                "file", "方案.txt", "text/plain", new byte[]{1})))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo(XmindFileService.CODE_UNSUPPORTED_TYPE);
        assertThatThrownBy(() -> service.upload(new MockMultipartFile(
                "file", "方案.xmind", "application/octet-stream", "not-zip".getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo(XmindFileService.CODE_INVALID_XMIND);
    }

    @Test
    void shouldCleanUploadedFileWhenMetadataInsertFails() throws Exception {
        when(mapper.insert(any(XmindFileEntity.class))).thenThrow(new IllegalStateException("数据库写入失败"));

        assertThatThrownBy(() -> service.upload(new MockMultipartFile(
                "file", "补偿测试.xmind", "application/octet-stream", validXmind("补偿"))))
                .isInstanceOf(IllegalStateException.class);

        Path userDir = storageRoot.resolve("user-1");
        assertThat(Files.exists(userDir)).isTrue();
        try (var files = Files.list(userDir)) {
            assertThat(files).isEmpty();
        }
    }

    @Test
    void shouldCreateBlankXmindAndRejectDuplicateName() throws Exception {
        when(mapper.insert(any(XmindFileEntity.class))).thenReturn(1);

        XmindFileSaved saved = service.create("新画布");

        assertThat(saved.fileName()).isEqualTo("新画布.xmind");
        byte[] bytes = Files.readAllBytes(storageRoot.resolve("user-1").resolve("新画布.xmind"));
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            boolean foundContent = false;
            while ((entry = zis.getNextEntry()) != null) {
                if ("content.json".equals(entry.getName())) {
                    JsonNode content = objectMapper.readTree(zis.readAllBytes());
                    assertThat(content.get(0).get("rootTopic").get("title").asText()).isEqualTo("新画布");
                    foundContent = true;
                }
            }
            assertThat(foundContent).isTrue();
        }
        assertThatThrownBy(() -> service.create("新画布"))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo(XmindFileService.CODE_ALREADY_EXISTS);
        assertThatThrownBy(() -> service.create("../越界"))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo(XmindFileService.CODE_INVALID_FILE_NAME);
        assertThatThrownBy(() -> service.create("名".repeat(101)))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo(XmindFileService.CODE_INVALID_FILE_NAME);
    }

    @Test
    void shouldOnlyReadFileBelongingToCurrentUser() throws Exception {
        when(mapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> service.loadContent("其他人的文件.xmind"))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo(XmindFileService.CODE_FILE_NOT_FOUND);

        XmindFileEntity unsafe = entity("user-1", "../secret.xmind");
        when(mapper.selectOne(any())).thenReturn(unsafe);
        assertThatThrownBy(() -> service.loadContent("../secret.xmind"))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo(XmindFileService.CODE_FILE_NOT_FOUND);
    }

    @Test
    void shouldSaveAtomicallyAndUpdateMetadata() throws Exception {
        Files.createDirectories(storageRoot.resolve("user-1"));
        Files.write(storageRoot.resolve("user-1").resolve("现有.xmind"), new byte[]{1});
        when(mapper.selectOne(any())).thenReturn(entity("user-1", "现有.xmind"));
        byte[] content = validXmind("更新后");

        XmindFileSaved saved = service.save("现有.xmind", new MockMultipartFile(
                "file", "ignored.xmind", "application/octet-stream", content));

        assertThat(saved.fileName()).isEqualTo("现有.xmind");
        assertThat(Files.readAllBytes(storageRoot.resolve("user-1").resolve("现有.xmind"))).isEqualTo(content);
        ArgumentCaptor<LambdaUpdateWrapper<XmindFileEntity>> wrapper =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(mapper).update(any(), wrapper.capture());
        wrapper.getValue().getSqlSegment();
        assertThat(wrapper.getValue().getParamNameValuePairs().values())
                .contains("user-1", "现有.xmind", (long) content.length);
    }

    @Test
    void shouldKeepOriginalFileWhenReplacementIsInvalid() throws Exception {
        Files.createDirectories(storageRoot.resolve("user-1"));
        Path file = storageRoot.resolve("user-1").resolve("现有.xmind");
        byte[] original = validXmind("原内容");
        Files.write(file, original);
        when(mapper.selectOne(any())).thenReturn(entity("user-1", "现有.xmind"));

        assertThatThrownBy(() -> service.save("现有.xmind", new MockMultipartFile(
                "file", "现有.xmind", "application/octet-stream", new byte[]{1})))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo(XmindFileService.CODE_INVALID_XMIND);

        assertThat(Files.readAllBytes(file)).isEqualTo(original);
        verify(mapper, never()).update(any(), any());
    }

    @Test
    void shouldDeletePhysicalFileAndMetadata() throws Exception {
        Files.createDirectories(storageRoot.resolve("user-1"));
        Path file = storageRoot.resolve("user-1").resolve("待删除.xmind");
        Files.write(file, validXmind("待删除"));
        when(mapper.selectOne(any())).thenReturn(entity("user-1", "待删除.xmind"));

        assertThat(service.delete("待删除.xmind")).isEqualTo("删除成功");
        assertThat(Files.exists(file)).isFalse();
        verify(mapper).delete(any());
    }

    private static void authenticate(String userId) {
        StackUserEntity user = new StackUserEntity();
        user.setId(userId);
        user.setEmpNo("0123456");
        user.setName("测试用户");
        user.setPasswordHash("hash");
        user.setPasswordVersion(1);
        user.setStatus("ACTIVE");
        StackUserDetails details = new StackUserDetails(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities()));
    }

    private static XmindFileEntity entity(String userId, String fileName) {
        XmindFileEntity entity = new XmindFileEntity();
        entity.setUserId(userId);
        entity.setFileName(fileName);
        entity.setOriginalName(fileName);
        entity.setFileSize(1L);
        return entity;
    }

    private static byte[] validXmind(String title) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(output)) {
            zip.putNextEntry(new ZipEntry("content.json"));
            String content = "[{\"rootTopic\":{\"id\":\"root\",\"title\":\""
                    + title + "\"}}]";
            zip.write(content.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return output.toByteArray();
    }

    private static byte[] validLegacyXmind(String contentXml) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(output)) {
            zip.putNextEntry(new ZipEntry("content.xml"));
            zip.write(contentXml.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return output.toByteArray();
    }
}
