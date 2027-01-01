package com.stack.xmind.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stack.auth.security.CurrentUserContext;
import com.stack.common.BusinessException;
import com.stack.xmind.dto.XmindFileItem;
import com.stack.xmind.dto.XmindFileSaved;
import com.stack.xmind.entity.XmindFileEntity;
import com.stack.xmind.mapper.XmindFileMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.helpers.DefaultHandler;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * XMind 文件服务：文件本体落盘到用户专属目录，元数据表控制归属。
 */
@Service
public class XmindFileService {

    public static final int CODE_UNSUPPORTED_TYPE = 40010;
    public static final int CODE_FILE_TOO_LARGE = 40011;
    public static final int CODE_INVALID_FILE_NAME = 40012;
    public static final int CODE_INVALID_XMIND = 40013;
    public static final int CODE_FILE_NOT_FOUND = 40410;
    public static final int CODE_ALREADY_EXISTS = 40910;

    private static final String EXTENSION = ".xmind";
    private static final String MSG_NOT_FOUND = "文件不存在或无权访问";
    private static final int MAX_BASE_NAME_LENGTH = 100;

    private final XmindFileMapper mapper;
    private final ObjectMapper objectMapper;
    private final Path storageRoot;
    private final long maxFileSizeBytes;

    public XmindFileService(XmindFileMapper mapper,
                            ObjectMapper objectMapper,
                            @Value("${stack.xmind.storage-root}") String storageRoot,
                            @Value("${stack.xmind.max-file-size-mb:20}") long maxFileSizeMb) {
        this.mapper = mapper;
        this.objectMapper = objectMapper;
        this.storageRoot = Paths.get(storageRoot).toAbsolutePath().normalize();
        this.maxFileSizeBytes = maxFileSizeMb * 1024 * 1024;
    }

    /**
     * 上传 .xmind 文件：校验类型、大小与压缩包结构后落盘并登记元数据。
     */
    public XmindFileSaved upload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(CODE_INVALID_FILE_NAME, "文件不能为空");
        }
        String originalName = file.getOriginalFilename();
        if (originalName == null || originalName.isBlank()
                || originalName.contains("/") || originalName.contains("\\")) {
            throw new BusinessException(CODE_INVALID_FILE_NAME, "文件名不合法");
        }
        if (!EXTENSION.equals(extensionOf(originalName))) {
            throw new BusinessException(CODE_UNSUPPORTED_TYPE, "仅支持上传 .xmind 文件");
        }
        if (file.getSize() > maxFileSizeBytes) {
            throw new BusinessException(CODE_FILE_TOO_LARGE,
                    "文件大小不能超过 " + (maxFileSizeBytes / 1024 / 1024) + "MB");
        }
        String baseName = cleanBaseName(originalName.substring(0, originalName.length() - EXTENSION.length()));
        if (baseName.isEmpty() || baseName.length() > MAX_BASE_NAME_LENGTH) {
            throw new BusinessException(CODE_INVALID_FILE_NAME, "文件名不合法");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException exception) {
            throw new BusinessException(500, "文件读取失败");
        }
        if (!isValidXmind(bytes)) {
            throw new BusinessException(CODE_INVALID_XMIND, "不是有效的 XMind 文件");
        }

        String userId = CurrentUserContext.requireUserId();
        Path userDir = userDirOf(userId);
        try {
            Files.createDirectories(userDir);
            String storedName = baseName + EXTENSION;
            int suffix = 0;
            while (Files.exists(userDir.resolve(storedName)) || metadataExists(userId, storedName)) {
                suffix++;
                storedName = baseName + "_" + System.currentTimeMillis()
                        + (suffix > 1 ? "_" + suffix : "") + EXTENSION;
            }
            Path target = resolveOwnedPath(userId, storedName);
            Files.write(target, bytes);

            LocalDateTime now = LocalDateTime.now();
            XmindFileEntity entity = new XmindFileEntity();
            entity.setUserId(userId);
            entity.setFileName(storedName);
            entity.setOriginalName(originalName);
            entity.setFileSize((long) bytes.length);
            entity.setCreateTime(now);
            entity.setUpdateTime(now);
            try {
                mapper.insert(entity);
            } catch (RuntimeException exception) {
                // 元数据写入失败时清理已落盘文件，避免产生无归属的孤儿文件。
                Files.deleteIfExists(target);
                throw exception;
            }
            return new XmindFileSaved(storedName, originalName, bytes.length, now);
        } catch (IOException exception) {
            throw new BusinessException(500, "文件保存失败");
        }
    }

    /**
     * 新建空白 XMind 文件（后端生成最小可用压缩包）。
     */
    public XmindFileSaved create(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            throw new BusinessException(CODE_INVALID_FILE_NAME, "文件名不能为空");
        }
        String name = fileName.trim();
        if (!name.toLowerCase(Locale.ROOT).endsWith(EXTENSION)) {
            name = name + EXTENSION;
        }
        if (!isSafeFileName(name)) {
            throw new BusinessException(CODE_INVALID_FILE_NAME, "文件名不合法");
        }
        String title = name.substring(0, name.length() - EXTENSION.length());
        if (title.length() > MAX_BASE_NAME_LENGTH) {
            throw new BusinessException(CODE_INVALID_FILE_NAME, "文件名不能超过 100 个字符");
        }

        String userId = CurrentUserContext.requireUserId();
        Path userDir = userDirOf(userId);
        try {
            Files.createDirectories(userDir);
            Path target = resolveOwnedPath(userId, name);
            if (Files.exists(target) || metadataExists(userId, name)) {
                throw new BusinessException(CODE_ALREADY_EXISTS, "同名文件已存在");
            }
            byte[] bytes = buildBlankXmind(title);
            Files.write(target, bytes);

            LocalDateTime now = LocalDateTime.now();
            XmindFileEntity entity = new XmindFileEntity();
            entity.setUserId(userId);
            entity.setFileName(name);
            entity.setOriginalName(name);
            entity.setFileSize((long) bytes.length);
            entity.setCreateTime(now);
            entity.setUpdateTime(now);
            try {
                mapper.insert(entity);
            } catch (RuntimeException exception) {
                Files.deleteIfExists(target);
                throw exception;
            }
            return new XmindFileSaved(name, name, bytes.length, now);
        } catch (IOException exception) {
            throw new BusinessException(500, "文件保存失败");
        }
    }

    /**
     * 当前用户的文件列表，按更新时间倒序。
     */
    public List<XmindFileItem> list() {
        String userId = CurrentUserContext.requireUserId();
        LambdaQueryWrapper<XmindFileEntity> query = new LambdaQueryWrapper<XmindFileEntity>()
                .eq(XmindFileEntity::getUserId, userId)
                .orderByDesc(XmindFileEntity::getUpdateTime);
        List<XmindFileEntity> entities = mapper.selectList(query);
        return entities.stream()
                .map(entity -> new XmindFileItem(
                        entity.getFileName(),
                        entity.getOriginalName(),
                        entity.getFileSize() == null ? 0L : entity.getFileSize(),
                        entity.getCreateTime(),
                        entity.getUpdateTime()))
                .toList();
    }

    /**
     * 读取当前用户指定文件的字节（先查归属再校验物理路径）。
     */
    public byte[] loadContent(String fileName) {
        String userId = CurrentUserContext.requireUserId();
        XmindFileEntity entity = findOwned(userId, fileName);
        Path target = resolveOwnedPath(userId, entity.getFileName());
        if (!Files.exists(target)) {
            throw new BusinessException(CODE_FILE_NOT_FOUND, MSG_NOT_FOUND);
        }
        try {
            return Files.readAllBytes(target);
        } catch (IOException exception) {
            throw new BusinessException(CODE_FILE_NOT_FOUND, MSG_NOT_FOUND);
        }
    }

    /**
     * 覆盖保存当前用户指定文件：先写同目录临时文件再原子替换，并更新元数据大小。
     */
    public XmindFileSaved save(String fileName, MultipartFile file) {
        String userId = CurrentUserContext.requireUserId();
        XmindFileEntity entity = findOwned(userId, fileName);
        Path target = resolveOwnedPath(userId, entity.getFileName());
        if (file == null || file.isEmpty()) {
            throw new BusinessException(CODE_INVALID_FILE_NAME, "文件内容不能为空");
        }
        if (file.getSize() > maxFileSizeBytes) {
            throw new BusinessException(CODE_FILE_TOO_LARGE,
                    "文件大小不能超过 " + (maxFileSizeBytes / 1024 / 1024) + "MB");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException exception) {
            throw new BusinessException(500, "文件读取失败");
        }
        if (!isValidXmind(bytes)) {
            throw new BusinessException(CODE_INVALID_XMIND, "不是有效的 XMind 文件");
        }

        Path userDir = userDirOf(userId);
        Path temp = null;
        try {
            temp = Files.createTempFile(userDir, "xmind-", ".tmp");
            Files.write(temp, bytes);
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            temp = null;
        } catch (IOException exception) {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException ignored) {
                    // 清理临时文件失败不覆盖原始错误。
                }
            }
            throw new BusinessException(500, "保存失败");
        }

        LocalDateTime now = LocalDateTime.now();
        mapper.update(null, new LambdaUpdateWrapper<XmindFileEntity>()
                .eq(XmindFileEntity::getUserId, userId)
                .eq(XmindFileEntity::getFileName, entity.getFileName())
                .set(XmindFileEntity::getFileSize, (long) bytes.length)
                .set(XmindFileEntity::getUpdateTime, now));
        return new XmindFileSaved(entity.getFileName(), entity.getOriginalName(), bytes.length, now);
    }

    /**
     * 删除当前用户的指定文件（物理文件 + 元数据记录）。
     */
    public String delete(String fileName) {
        String userId = CurrentUserContext.requireUserId();
        XmindFileEntity entity = findOwned(userId, fileName);
        Path target = resolveOwnedPath(userId, entity.getFileName());
        try {
            Files.deleteIfExists(target);
        } catch (IOException exception) {
            throw new BusinessException(500, "删除失败");
        }
        mapper.delete(new LambdaQueryWrapper<XmindFileEntity>()
                .eq(XmindFileEntity::getUserId, userId)
                .eq(XmindFileEntity::getFileName, entity.getFileName()));
        return "删除成功";
    }

    private XmindFileEntity findOwned(String userId, String fileName) {
        if (fileName == null || fileName.isBlank() || fileName.contains("/") || fileName.contains("\\")) {
            throw new BusinessException(CODE_FILE_NOT_FOUND, MSG_NOT_FOUND);
        }
        XmindFileEntity entity = mapper.selectOne(new LambdaQueryWrapper<XmindFileEntity>()
                .eq(XmindFileEntity::getUserId, userId)
                .eq(XmindFileEntity::getFileName, fileName));
        if (entity == null) {
            throw new BusinessException(CODE_FILE_NOT_FOUND, MSG_NOT_FOUND);
        }
        return entity;
    }

    private Path userDirOf(String userId) {
        Path userDir = storageRoot.resolve(userId).normalize();
        if (!userDir.startsWith(storageRoot)) {
            throw new BusinessException(CODE_INVALID_FILE_NAME, "文件名不合法");
        }
        return userDir;
    }

    private Path resolveOwnedPath(String userId, String fileName) {
        Path userDir = userDirOf(userId);
        Path target = userDir.resolve(fileName).normalize();
        if (!target.startsWith(userDir)) {
            throw new BusinessException(CODE_FILE_NOT_FOUND, MSG_NOT_FOUND);
        }
        return target;
    }

    private boolean metadataExists(String userId, String fileName) {
        Long count = mapper.selectCount(new LambdaQueryWrapper<XmindFileEntity>()
                .eq(XmindFileEntity::getUserId, userId)
                .eq(XmindFileEntity::getFileName, fileName));
        return count != null && count > 0;
    }

    /**
     * 校验字节是否为合法 XMind 压缩包：兼容新格式 content.json 与旧格式 content.xml。
     */
    private boolean isValidXmind(byte[] bytes) {
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                String entryName = entry.getName().startsWith("/") ? entry.getName().substring(1) : entry.getName();
                if ("content.json".equals(entryName)) {
                    byte[] content = readBounded(zis, maxFileSizeBytes);
                    if (content == null) {
                        return false;
                    }
                    JsonNode node = objectMapper.readTree(content);
                    if (node == null || !node.isArray() || node.isEmpty()) {
                        return false;
                    }
                    JsonNode rootTopic = node.get(0).get("rootTopic");
                    return rootTopic != null && rootTopic.isObject();
                }
                if ("content.xml".equals(entryName)) {
                    byte[] content = readBounded(zis, maxFileSizeBytes);
                    return content != null && isValidLegacyContentXml(content);
                }
            }
        } catch (IOException exception) {
            return false;
        }
        return false;
    }

    /** 校验旧版 XMind（XMind 8 等）的 content.xml，并关闭外部实体避免 XXE。 */
    private boolean isValidLegacyContentXml(byte[] content) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            factory.setNamespaceAware(true);
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setErrorHandler(new DefaultHandler() {
                @Override
                public void error(SAXParseException exception) throws SAXException {
                    throw exception;
                }

                @Override
                public void fatalError(SAXParseException exception) throws SAXException {
                    throw exception;
                }
            });
            Document document = builder.parse(new ByteArrayInputStream(content));
            Element root = document.getDocumentElement();
            String rootName = root.getLocalName() != null ? root.getLocalName() : root.getTagName();
            if (!"xmap-content".equals(rootName)) {
                return false;
            }
            boolean hasSheet = root.getElementsByTagNameNS("*", "sheet").getLength() > 0
                    || root.getElementsByTagName("sheet").getLength() > 0;
            boolean hasTopic = root.getElementsByTagNameNS("*", "topic").getLength() > 0
                    || root.getElementsByTagName("topic").getLength() > 0;
            return hasSheet && hasTopic;
        } catch (Exception exception) {
            return false;
        }
    }

    /** 限制 content.json 解压后的读取量，避免压缩包解压膨胀耗尽内存。 */
    private static byte[] readBounded(ZipInputStream input, long limit) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        long total = 0;
        int length;
        while ((length = input.read(buffer)) != -1) {
            total += length;
            if (total > limit) {
                return null;
            }
            output.write(buffer, 0, length);
        }
        return output.toByteArray();
    }

    /**
     * 构造最小可用的 XMind 压缩包（content.json + metadata.json + manifest.json）。
     */
    private byte[] buildBlankXmind(String title) {
        Map<String, Object> rootTopic = new LinkedHashMap<>();
        rootTopic.put("id", uuid());
        rootTopic.put("title", title);
        Map<String, Object> children = new LinkedHashMap<>();
        children.put("attached", new ArrayList<>());
        rootTopic.put("children", children);

        Map<String, Object> sheet = new LinkedHashMap<>();
        sheet.put("id", uuid());
        sheet.put("class", "sheet");
        sheet.put("title", "画布 1");
        sheet.put("rootTopic", rootTopic);

        Map<String, Object> metadata = new LinkedHashMap<>();
        Map<String, Object> creator = new LinkedHashMap<>();
        creator.put("name", "stack");
        creator.put("version", "1.0");
        metadata.put("creator", creator);

        String manifest = "{\"file-entries\":{\"content.json\":{},\"metadata.json\":{}}}";
        try (ByteArrayOutputStream bos = new ByteArrayOutputStream();
             ZipOutputStream zos = new ZipOutputStream(bos)) {
            writeEntry(zos, "content.json", objectMapper.writeValueAsBytes(List.of(sheet)));
            writeEntry(zos, "metadata.json", objectMapper.writeValueAsBytes(metadata));
            writeEntry(zos, "manifest.json", manifest.getBytes(StandardCharsets.UTF_8));
            zos.finish();
            return bos.toByteArray();
        } catch (IOException exception) {
            throw new BusinessException(500, "生成空白 XMind 失败");
        }
    }

    private static void writeEntry(ZipOutputStream zos, String name, byte[] data) throws IOException {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(data);
        zos.closeEntry();
    }

    private static String uuid() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private static String extensionOf(String fileName) {
        int dot = fileName.lastIndexOf('.');
        if (dot < 0) {
            return "";
        }
        return fileName.substring(dot).toLowerCase(Locale.ROOT);
    }

    private static boolean isSafeFileName(String fileName) {
        if (fileName.contains("..") || fileName.contains("/") || fileName.contains("\\")) {
            return false;
        }
        String base = fileName.substring(0, fileName.length() - EXTENSION.length());
        if (base.isBlank()) {
            return false;
        }
        for (int i = 0; i < fileName.length(); i++) {
            if (isIllegalNameChar(fileName.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static String cleanBaseName(String baseName) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < baseName.length(); i++) {
            char c = baseName.charAt(i);
            if (!isIllegalNameChar(c)) {
                builder.append(c);
            }
        }
        return builder.toString().trim();
    }

    private static boolean isIllegalNameChar(char c) {
        if (c < 0x20 || c == 0x7f) {
            return true;
        }
        return c == '/' || c == '\\' || c == ':' || c == '*' || c == '?'
                || c == '"' || c == '<' || c == '>' || c == '|';
    }
}
