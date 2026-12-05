package io.github.nimscreation.policylens.document.controller;

import io.github.nimscreation.policylens.document.extraction.ClaimFormParser;
import io.github.nimscreation.policylens.document.extraction.ClaimFormParser.ClaimFormFields;
import io.github.nimscreation.policylens.document.extraction.HospitalBillParser;
import io.github.nimscreation.policylens.document.extraction.HospitalBillParser.BillFields;
import io.github.nimscreation.policylens.document.extraction.PdfTextExtractor.PageText;
import io.github.nimscreation.policylens.document.service.ClaimDocumentExtractionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.List;

@RestController
@RequestMapping("/api/claims/{claimReference}/documents")
@RequiredArgsConstructor
public class ClaimDocumentExtractionController {

    private final ClaimDocumentExtractionService extractionService;
    private final HospitalBillParser billParser;
    private final ClaimFormParser claimFormParser;

    @GetMapping("/{documentId}/text")
    public Mono<List<PageText>> getDocumentText(
            @PathVariable("claimReference") String claimReference,
            @PathVariable("documentId") Long documentId) {

        return loadPages(claimReference, documentId);
    }

    @GetMapping("/{documentId}/bill-fields")
    public Mono<BillFields> getBillFields(
            @PathVariable("claimReference") String claimReference,
            @PathVariable("documentId") Long documentId) {

        return loadPages(claimReference, documentId).map(billParser::parse);
    }

    @GetMapping("/{documentId}/claim-form-fields")
    public Mono<ClaimFormFields> getClaimFormFields(
            @PathVariable("claimReference") String claimReference,
            @PathVariable("documentId") Long documentId) {

        return loadPages(claimReference, documentId).map(claimFormParser::parse);
    }

    private Mono<List<PageText>> loadPages(String claimReference, Long documentId) {
        return Mono.fromCallable(() -> extractionService.extract(claimReference, documentId)
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND, "Document not found for this claim")))
                .subscribeOn(Schedulers.boundedElastic())
                .onErrorMap(ClaimDocumentExtractionService.UnreadablePdfException.class,
                        error -> new ResponseStatusException(
                                HttpStatus.UNPROCESSABLE_ENTITY, error.getMessage(), error));
    }
}