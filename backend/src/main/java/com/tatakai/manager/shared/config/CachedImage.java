package com.tatakai.manager.shared.config;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.DigestUtils;

/**
 * Imagem guardada pelo navegador e revalidada a cada uso: com o mesmo ETag o Spring responde 304 sem corpo.
 * A autorização continua sendo checada em toda requisição (no-cache), e nenhum proxy guarda (private).
 */
public final class CachedImage {

    private CachedImage() {
    }

    public static ResponseEntity<byte[]> of(String contentType, byte[] data) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noCache().cachePrivate())
                .eTag('"' + DigestUtils.md5DigestAsHex(data) + '"')
                .contentType(MediaType.parseMediaType(contentType))
                .body(data);
    }
}
