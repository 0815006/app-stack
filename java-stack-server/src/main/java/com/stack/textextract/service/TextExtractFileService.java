package com.stack.textextract.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.stack.auth.security.CurrentUserContext;
import com.stack.common.BusinessException;
import com.stack.textextract.dto.TextExtractFileItem;
import com.stack.textextract.dto.TextExtractFileUploaded;
import com.stack.textextract.entity.TextExtractFileEntity;
import com.stack.textextract.mapper.TextExtractFileMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 文本提取文件服务：文件本体落盘到用户专属目录，元数据表控制归属。
 */
@Service
public class TextExtractFileService {

    public static final int CODE_UNSUPPORTED_TYPE = 40010;
    public static final int CODE_FILE_TOO_LARGE = 40011;
    public static final int CODE_INVALID_FILE_NAME = 40012;
    public static final int CODE_FILE_NOT_FOUND = 40410;

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(".docx", ".xlsx", ".xls");
    private static final String MSG_NOT_FOUND = "文件不存在或无权访问";

    private final TextExtractFileMapper mapper;
    private final Path storageRoot;
    private final long maxFileSizeBytes;

    public TextExtractFileService(TextExtractFileMapper mapper,
                                  @Value("${stack.text-extract.storage-root}") String storageRoot,
                                  @Value("${stack.text-extract.max-file-size-mb:20}") long maxFileSizeMb) {
        this.mapper = mapper;
        this.storageRoot = Paths.get(storageRoot).toAbsolutePath().normalize();
        this.maxFileSizeBytes = maxFileSizeMb * 1024 * 1024;
    }

    public TextExtractFileUploaded upload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(CODE_INVALID_FILE_NAME, "文件不能为空");
        }
        String originalName = file.getOriginalFilename();
        if (originalName == null || originalName.isBlank()
                || originalName.contains("/") || originalName.contains("\\")) {
            throw new BusinessException(CODE_INVALID_FILE_NAME, "文件名不合法");
        }
        String extension = extensionOf(originalName);
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new BusinessException(CODE_UNSUPPORTED_TYPE, "仅支持上传 Word (.docx) 和 Excel (.xlsx/.xls) 文件");
        }
        if (file.getSize() > maxFileSizeBytes) {
            throw new BusinessException(CODE_FILE_TOO_LARGE,
                    "文件大小不能超过 " + (maxFileSizeBytes / 1024 / 1024) + "MB");
        }
        String baseName = cleanBaseName(originalName.substring(0, originalName.length() - extension.length()));
        if (baseName.isEmpty()) {
            throw new BusinessException(CODE_INVALID_FILE_NAME, "文件名不合法");
        }

        String userId = CurrentUserContext.requireUserId();
        Path userDir = storageRoot.resolve(userId).normalize();
        if (!userDir.startsWith(storageRoot)) {
            throw new BusinessException(CODE_INVALID_FILE_NAME, "文件名不合法");
        }
        try {
            Files.createDirectories(userDir);
            String storedName = baseName + extension;
            int suffix = 0;
            while (Files.exists(userDir.resolve(storedName)) || metadataExists(userId, storedName)) {
                suffix++;
                storedName = baseName + "_" + System.currentTimeMillis()
                        + (suffix > 1 ? "_" + suffix : "") + extension;
            }
            Path target = userDir.resolve(storedName).normalize();
            if (!target.startsWith(userDir)) {
                throw new BusinessException(CODE_INVALID_FILE_NAME, "文件名不合法");
            }
            try (InputStream input = file.getInputStream()) {
                Files.copy(input, target);
            }

            TextExtractFileEntity entity = new TextExtractFileEntity();
            entity.setUserId(userId);
            entity.setFileName(storedName);
            entity.setOriginalName(originalName);
            entity.setFileSize(file.getSize());
            entity.setFileType(fileTypeOf(extension));
            try {
                mapper.insert(entity);
            } catch (RuntimeException exception) {
                Files.deleteIfExists(target);
                throw exception;
            }
            return new TextExtractFileUploaded(storedName, originalName, file.getSize(), entity.getFileType());
        } catch (IOException exception) {
            throw new BusinessException(500, "文件保存失败");
        }
    }

    public List<TextExtractFileItem> list() {
        String userId = CurrentUserContext.requireUserId();
        LambdaQueryWrapper<TextExtractFileEntity> query = new LambdaQueryWrapper<TextExtractFileEntity>()
                .eq(TextExtractFileEntity::getUserId, userId)
                .orderByDesc(TextExtractFileEntity::getCreateTime);
        List<TextExtractFileEntity> entities = mapper.selectList(query);
        return entities.stream()
                .map(entity -> new TextExtractFileItem(
                        entity.getFileName(),
                        entity.getOriginalName(),
                        entity.getFileSize() == null ? 0L : entity.getFileSize(),
                        entity.getFileType(),
                        entity.getCreateTime()))
                .toList();
    }

    public byte[] loadContent(String fileName) {
        String userId = CurrentUserContext.requireUserId();
        TextExtractFileEntity entity = findOwned(userId, fileName);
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

    public String delete(String fileName) {
        String userId = CurrentUserContext.requireUserId();
        TextExtractFileEntity entity = findOwned(userId, fileName);
        Path target = resolveOwnedPath(userId, entity.getFileName());
        try {
            Files.deleteIfExists(target);
        } catch (IOException exception) {
            throw new BusinessException(500, "删除失败");
        }
        mapper.delete(new LambdaQueryWrapper<TextExtractFileEntity>()
                .eq(TextExtractFileEntity::getUserId, userId)
                .eq(TextExtractFileEntity::getFileName, entity.getFileName()));
        return "删除成功";
    }

    private TextExtractFileEntity findOwned(String userId, String fileName) {
        if (fileName == null || fileName.isBlank() || fileName.contains("/") || fileName.contains("\\")) {
            throw new BusinessException(CODE_FILE_NOT_FOUND, MSG_NOT_FOUND);
        }
        TextExtractFileEntity entity = mapper.selectOne(new LambdaQueryWrapper<TextExtractFileEntity>()
                .eq(TextExtractFileEntity::getUserId, userId)
                .eq(TextExtractFileEntity::getFileName, fileName));
        if (entity == null) {
            throw new BusinessException(CODE_FILE_NOT_FOUND, MSG_NOT_FOUND);
        }
        return entity;
    }

    private Path resolveOwnedPath(String userId, String fileName) {
        Path userDir = storageRoot.resolve(userId).normalize();
        Path target = userDir.resolve(fileName).normalize();
        if (!target.startsWith(userDir)) {
            throw new BusinessException(CODE_FILE_NOT_FOUND, MSG_NOT_FOUND);
        }
        return target;
    }

    private boolean metadataExists(String userId, String fileName) {
        Long count = mapper.selectCount(new LambdaQueryWrapper<TextExtractFileEntity>()
                .eq(TextExtractFileEntity::getUserId, userId)
                .eq(TextExtractFileEntity::getFileName, fileName));
        return count != null && count > 0;
    }

    private static String extensionOf(String fileName) {
        int dot = fileName.lastIndexOf('.');
        if (dot < 0) {
            return "";
        }
        return fileName.substring(dot).toLowerCase(Locale.ROOT);
    }

    private static String fileTypeOf(String extension) {
        return ".xlsx".equals(extension) || ".xls".equals(extension) ? "excel" : "word";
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
