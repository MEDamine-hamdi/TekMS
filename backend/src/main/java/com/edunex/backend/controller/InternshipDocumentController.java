package com.edunex.backend.controller;

import com.edunex.backend.dto.InternshipDocDto;
import com.edunex.backend.service.InternshipDocumentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class InternshipDocumentController {

    private static final String ADMIN = "hasRole('ADMIN_AGENT') and hasAuthority('INTERNSHIPS_MANAGE')";

    private final InternshipDocumentService service;

    @GetMapping("/api/student/internship-documents")
    @PreAuthorize("hasRole('STUDENT')")
    public List<InternshipDocDto.Item> mine(Authentication auth) {
        return service.mine(auth.getName());
    }

    @PostMapping(value = "/api/student/internships/{id}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<InternshipDocDto.DocView> upload(@PathVariable Long id, @RequestParam("kind") String kind,
                                                           @RequestParam("file") MultipartFile file, Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.upload(auth.getName(), id, kind, file));
    }

    @GetMapping("/api/student/internship-documents/{id}/file")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<Resource> myFile(@PathVariable Long id, Authentication auth) {
        return respond(service.myFile(auth.getName(), id));
    }

    @GetMapping("/api/admin/internship-documents")
    @PreAuthorize(ADMIN)
    public List<InternshipDocDto.AdminRow> list(@RequestParam(required = false) String status) {
        return service.list(status);
    }

    @GetMapping("/api/admin/internship-documents/{id}/file")
    @PreAuthorize(ADMIN)
    public ResponseEntity<Resource> adminFile(@PathVariable Long id) {
        return respond(service.adminFile(id));
    }

    @PostMapping("/api/admin/internship-documents/{id}/accept")
    @PreAuthorize(ADMIN)
    public ResponseEntity<Void> accept(@PathVariable Long id, @Valid @RequestBody InternshipDocDto.AcceptRequest request, Authentication auth) {
        service.accept(id, auth.getName(), request.note());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/admin/internship-documents/{id}/reject")
    @PreAuthorize(ADMIN)
    public ResponseEntity<Void> reject(@PathVariable Long id, @Valid @RequestBody InternshipDocDto.RejectRequest request, Authentication auth) {
        service.reject(id, auth.getName(), request.reason());
        return ResponseEntity.noContent().build();
    }

    private static ResponseEntity<Resource> respond(InternshipDocumentService.FileData d) {
        MediaType type = MediaTypeFactory.getMediaType(d.filename()).orElse(MediaType.APPLICATION_OCTET_STREAM);
        return ResponseEntity.ok().contentType(type)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(d.filename()).build().toString())
                .body(d.resource());
    }
}