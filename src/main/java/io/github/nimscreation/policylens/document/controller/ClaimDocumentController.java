package io.github.nimscreation.policylens.document.controller;

import io.github.nimscreation.policylens.document.dto.ClaimDocumentResponse;
import io.github.nimscreation.policylens.document.service.ClaimDocumentService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.io.InputStream;
import java.util.List;

@RestController
@RequestMapping("/api/claims/{claimReference}/documents")
@RequiredArgsConstructor
public class ClaimDocumentController {

    private final ClaimDocumentService documentService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<ClaimDocumentResponse> uploadDocument(
            @PathVariable("claimReference") String claimReference,
            @RequestPart("file") FilePart file) {

        return Mono.fromCallable(() -> {
                    MediaType contentType = file.headers().getContentType();

                    try (InputStream source = DataBufferUtils.subscriberInputStream(file.content(), 1)) {
                        return documentService.upload(
                                        claimReference,
                                        file.filename(),
                                        contentType == null ? null : contentType.toString(),
                                        source)
                                .orElseThrow(() -> new ResponseStatusException(
                                        HttpStatus.NOT_FOUND, "Claim not found"));
                    }
                }).subscribeOn(Schedulers.boundedElastic())
                .onErrorMap(IllegalArgumentException.class, error ->
                        new ResponseStatusException(
                                HttpStatus.BAD_REQUEST, error.getMessage(), error));
    }

    @GetMapping
    public Mono<List<ClaimDocumentResponse>> listDocuments(
            @PathVariable("claimReference") String claimReference) {

        return Mono.fromCallable(() -> documentService.listByClaimReference(claimReference)
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND, "Claim not found")))
                .subscribeOn(Schedulers.boundedElastic());
    }
}