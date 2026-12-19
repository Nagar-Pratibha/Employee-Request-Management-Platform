package com.example.employeeplatform.request.controller;

import com.example.employeeplatform.common.PageResponse;
import com.example.employeeplatform.request.dto.RequestDtos.CreateRequestDto;
import com.example.employeeplatform.request.dto.RequestDtos.HistoryEntryDto;
import com.example.employeeplatform.request.dto.RequestDtos.PrivateRequestDto;
import com.example.employeeplatform.request.dto.RequestDtos.PublicRequestDto;
import com.example.employeeplatform.request.dto.RequestDtos.RequestSummaryDto;
import com.example.employeeplatform.request.dto.RequestDtos.RequestTypeDto;
import com.example.employeeplatform.request.dto.RequestDtos.UpdateRequestDto;
import com.example.employeeplatform.request.enums.RequestStatus;
import com.example.employeeplatform.request.service.RequestQueryService;
import com.example.employeeplatform.request.service.RequestService;
import com.example.employeeplatform.security.AuthenticatedEmployee;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Employee request endpoints (design doc section 10). */
@RestController
@RequestMapping("/api")
public class RequestController {

    private final RequestService requestService;
    private final RequestQueryService queryService;

    public RequestController(RequestService requestService, RequestQueryService queryService) {
        this.requestService = requestService;
        this.queryService = queryService;
    }

    @GetMapping("/request-types")
    public List<RequestTypeDto> requestTypes() {
        return queryService.activeTypes();
    }

    @PostMapping("/requests")
    public ResponseEntity<PrivateRequestDto> submit(@AuthenticationPrincipal AuthenticatedEmployee me,
                                                    @Valid @RequestBody CreateRequestDto body) {
        PrivateRequestDto created = requestService.submit(me, body);
        return ResponseEntity.created(URI.create("/api/requests/" + created.id())).body(created);
    }

    @GetMapping("/requests/my")
    public PageResponse<PrivateRequestDto> my(@AuthenticationPrincipal AuthenticatedEmployee me,
                                              @RequestParam(required = false) RequestStatus status,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "20") int size) {
        return queryService.myRequests(me, status, page, size);
    }

    @GetMapping("/requests/summary")
    public RequestSummaryDto summary(@AuthenticationPrincipal AuthenticatedEmployee me) {
        return queryService.summary(me);
    }

    @GetMapping("/requests/public")
    public PageResponse<PublicRequestDto> publicRequests(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) RequestStatus status,
            @RequestParam(required = false) String employee,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return queryService.publicRequests(from, to, type, status, employee, page, size);
    }

    @GetMapping("/requests/{id}")
    public PrivateRequestDto details(@AuthenticationPrincipal AuthenticatedEmployee me, @PathVariable Long id) {
        return queryService.requestDetails(me, id);
    }

    @PutMapping("/requests/{id}")
    public PrivateRequestDto update(@AuthenticationPrincipal AuthenticatedEmployee me, @PathVariable Long id,
                                    @Valid @RequestBody UpdateRequestDto body) {
        return requestService.update(me, id, body);
    }

    @PatchMapping("/requests/{id}/cancel")
    public PrivateRequestDto cancel(@AuthenticationPrincipal AuthenticatedEmployee me, @PathVariable Long id) {
        return requestService.cancel(me, id);
    }

    @GetMapping("/requests/{id}/history")
    public List<HistoryEntryDto> history(@AuthenticationPrincipal AuthenticatedEmployee me,
                                         @PathVariable Long id) {
        return queryService.history(me, id);
    }
}
