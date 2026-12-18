package com.yingjian.api.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yingjian.api.mapper.CraftWorkMapper;
import com.yingjian.api.model.Models.CraftWork;
import com.yingjian.api.model.Models.CraftWorkCard;
import com.yingjian.api.model.Models.CraftWorkPage;
import com.yingjian.api.model.Models.CraftWorkUpload;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CraftWorkService {
    private static final Set<String> KINDS = Set.of("paper_cut", "tie_dye", "wood_type");
    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};

    private final CraftWorkMapper craftWorks;
    private final Path root;
    private final int maxPerMember;
    private final long maxFileBytes;

    public CraftWorkService(
            CraftWorkMapper craftWorks,
            @Value("${app.craft-works.storage-dir:./data/craft-works}") String storageDir,
            @Value("${app.craft-works.max-per-member:50}") int maxPerMember,
            @Value("${app.craft-works.max-file-bytes:10485760}") long maxFileBytes) {
        this.craftWorks = craftWorks;
        this.root = Path.of(storageDir).toAbsolutePath().normalize();
        this.maxPerMember = maxPerMember;
        this.maxFileBytes = maxFileBytes;
    }

    public CraftWorkUpload upload(long owner, String rawClientId, String kind, String rawTitle,
                                  String rawCreatedAt, Integer schemaVersion, MultipartFile image) {
        String clientId = parseClientId(rawClientId);
        if (kind == null || !KINDS.contains(kind)) {
            throw badRequest("请选择有效的工坊作品类型（paper_cut、tie_dye 或 wood_type）");
        }
        String title = rawTitle == null ? "" : rawTitle.strip();
        if (title.isEmpty() || title.length() > 64) {
            throw badRequest("作品标题须为 1 至 64 个字符");
        }
        String createdAt = parseCreatedAt(rawCreatedAt);
        if (schemaVersion == null || schemaVersion != 1) {
            throw badRequest("当前仅支持 schemaVersion = 1");
        }
        if (image == null || image.isEmpty()) {
            throw badRequest("请上传 PNG 成品图片");
        }
        String contentType = image.getContentType();
        if (contentType != null && !contentType.isBlank()) {
            String media = contentType.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
            if (!"image/png".equals(media)) {
                throw badRequest("仅支持上传 image/png 格式图片");
            }
        }
        if (image.getSize() > maxFileBytes) {
            throw tooLarge();
        }

        CraftWork existing = findByClientId(owner, clientId);
        if (existing != null) {
            return new CraftWorkUpload(new CraftWorkCard(existing), false);
        }
        if (craftWorks.countMatches(owner, null) >= maxPerMember) {
            throw badRequest("云端工坊作品最多保存 " + maxPerMember + " 件");
        }

        String storageKey = owner + "/" + clientId + "-" + UUID.randomUUID() + ".png";
        Path target = resolveSafe(storageKey);
        long sizeBytes = writePng(image, target);

        CraftWork record = new CraftWork();
        record.ownerId = owner;
        record.clientId = clientId;
        record.kind = kind;
        record.title = title;
        record.createdAt = createdAt;
        record.schemaVersion = schemaVersion;
        record.storageKey = storageKey;
        record.sizeBytes = sizeBytes;
        try {
            craftWorks.insert(record);
            return new CraftWorkUpload(new CraftWorkCard(record), true);
        } catch (DuplicateKeyException raceDuplicate) {
            deleteQuietly(target);
            CraftWork concurrent = findByClientId(owner, clientId);
            if (concurrent != null) {
                return new CraftWorkUpload(new CraftWorkCard(concurrent), false);
            }
            throw raceDuplicate;
        } catch (RuntimeException failure) {
            deleteQuietly(target);
            throw failure;
        }
    }

    public CraftWorkPage list(long owner, String kind, String page, String size) {
        if (kind != null && !KINDS.contains(kind)) {
            throw badRequest("请选择有效的工坊作品类型（paper_cut、tie_dye 或 wood_type）");
        }
        Pagination pagination = Pagination.of(page, size);
        var items = craftWorks.list(owner, kind, pagination.size(), pagination.offset())
                .stream().map(CraftWorkCard::new).toList();
        Long total = pagination.enabled() ? craftWorks.countMatches(owner, kind) : null;
        return new CraftWorkPage(items, total);
    }

    public Resource loadImage(long owner, long id) {
        CraftWork work = findOwned(owner, id);
        Path file = resolveSafe(work.storageKey);
        if (!Files.isRegularFile(file)) throw missing();
        return new FileSystemResource(file);
    }

    public void delete(long owner, long id) {
        CraftWork work = findOwned(owner, id);
        if (craftWorks.delete(Wrappers.<CraftWork>query().eq("id", id).eq("owner_id", owner)) == 0) {
            throw missing();
        }
        deleteQuietly(resolveSafe(work.storageKey));
    }

    private CraftWork findByClientId(long owner, String clientId) {
        return craftWorks.selectOne(Wrappers.<CraftWork>query()
                .eq("owner_id", owner).eq("client_id", clientId));
    }

    private CraftWork findOwned(long owner, long id) {
        if (id < 1) throw badRequest("作品编号必须大于 0");
        CraftWork work = craftWorks.selectOne(Wrappers.<CraftWork>query()
                .eq("id", id).eq("owner_id", owner));
        if (work == null) throw missing();
        return work;
    }

    private String parseClientId(String raw) {
        if (raw == null || raw.isBlank()) throw badRequest("clientId 必须是合法的 UUID");
        try {
            return UUID.fromString(raw.strip()).toString().toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException invalid) {
            throw badRequest("clientId 必须是合法的 UUID");
        }
    }

    private String parseCreatedAt(String raw) {
        if (raw == null || raw.isBlank()) throw badRequest("createdAt 必须是 UTC ISO 8601 时间");
        try {
            return Instant.parse(raw.strip()).truncatedTo(ChronoUnit.SECONDS).toString();
        } catch (DateTimeParseException invalid) {
            throw badRequest("createdAt 必须是 UTC ISO 8601 时间");
        }
    }

    private long writePng(MultipartFile image, Path target) {
        Path parent = target.getParent();
        Path temp = null;
        try {
            Files.createDirectories(parent);
            temp = Files.createTempFile(parent, "upload-", ".tmp");
            long total = 0;
            byte[] header = new byte[PNG_SIGNATURE.length];
            int headerRead = 0;
            try (InputStream input = image.getInputStream();
                 OutputStream output = Files.newOutputStream(temp)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    if (headerRead < PNG_SIGNATURE.length) {
                        int copy = Math.min(read, PNG_SIGNATURE.length - headerRead);
                        System.arraycopy(buffer, 0, header, headerRead, copy);
                        headerRead += copy;
                    }
                    total += read;
                    if (total > maxFileBytes) throw tooLarge();
                    output.write(buffer, 0, read);
                }
            }
            if (headerRead < PNG_SIGNATURE.length) throw badRequest("上传的文件不是有效的 PNG 图片");
            for (int i = 0; i < PNG_SIGNATURE.length; i++) {
                if (header[i] != PNG_SIGNATURE[i]) throw badRequest("上传的文件不是有效的 PNG 图片");
            }
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            temp = null;
            return total;
        } catch (ResponseStatusException validation) {
            throw validation;
        } catch (IOException failure) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "保存作品图片失败", failure);
        } finally {
            if (temp != null) deleteQuietly(temp);
        }
    }

    private Path resolveSafe(String storageKey) {
        Path resolved = root.resolve(storageKey).normalize();
        if (!resolved.startsWith(root)) throw missing();
        return resolved;
    }

    private void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            LoggerFactory.getLogger(CraftWorkService.class).warn("Failed to remove craft work file {}", path.getFileName());
        }
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private ResponseStatusException tooLarge() {
        return new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "图片大小超过限制");
    }

    private ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "该工坊作品不存在");
    }
}
