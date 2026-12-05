package io.github.nimscreation.policylens.document.controller;

import io.github.nimscreation.policylens.document.service.ClaimDocumentContentService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.Locale;

@RestController
@RequestMapping("/api/claims/{claimReference}/documents")
@RequiredArgsConstructor
public class ClaimDocumentContentController {

    private static final int BUFFER_SIZE = 8192;

    private final ClaimDocumentContentService contentService;

    @GetMapping("/{documentId}/content")
    public Mono<Void> downloadDocument(
            @PathVariable("claimReference") String claimReference,
            @PathVariable("documentId") Long documentId,
            ServerHttpResponse response) {

        return Mono.fromCallable(() -> contentService.findContent(claimReference, documentId)
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND, "Document not found for this claim")))
                .subscribeOn(Schedulers.boundedElastic())
                .flatMap(document -> {
                    String extension = document.originalFilename()
                            .toLowerCase(Locale.ROOT).endsWith(".pdf") ? ".pdf" : ".bin";
                    String downloadName = "document-" + documentId + extension;

                    response.getHeaders().setContentType(MediaType.APPLICATION_OCTET_STREAM);
                    response.getHeaders().setContentLength(document.fileSizeBytes());
                    response.getHeaders().setContentDisposition(
                            ContentDisposition.attachment().filename(downloadName).build());

                    Flux<DataBuffer> body = DataBufferUtils.readInputStream(
                                    document.openStream(), response.bufferFactory(), BUFFER_SIZE)
                            .subscribeOn(Schedulers.boundedElastic());

                    return response.writeWith(body);
                });
    }
}