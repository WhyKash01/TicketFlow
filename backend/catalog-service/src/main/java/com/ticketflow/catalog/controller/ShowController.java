package com.ticketflow.catalog.controller;

import com.ticketflow.catalog.model.Show;
import com.ticketflow.catalog.service.CatalogService;
import com.ticketflow.common.dto.ApiResponse;
import com.ticketflow.common.dto.ShowDto;
import com.ticketflow.common.dto.ShowPriceTierDto;
import com.ticketflow.common.enums.ScreenFormat;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/catalog/shows")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class ShowController {
    private final CatalogService catalogService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<ShowDto>>> getShows(
            @RequestParam(required = false) Long movieId,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        if (movieId != null) {
            List<ShowDto> shows = catalogService.getShowsForMovie(movieId, city, date);
            return ResponseEntity.ok(ApiResponse.success(shows, "Shows fetched for movie"));
        }
        return ResponseEntity.ok(ApiResponse.success(List.of(), "Please provide a movieId to list shows"));
    }

    @GetMapping("/filter")
    public ResponseEntity<ApiResponse<Page<ShowDto>>> filterShows(
            @RequestParam(required = false) Long movieId,
            @RequestParam(required = false) Long theatreId,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) ScreenFormat format,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Pageable pageable = PageRequest.of(
                Math.max(page, 0),
                Math.min(Math.max(size, 1), 100),
                Sort.by("showDate").ascending().and(Sort.by("startTime").ascending())
        );
        Page<ShowDto> result = catalogService.filterShows(movieId, theatreId, city, date, format, maxPrice, pageable);
        return ResponseEntity.ok(ApiResponse.success(result, "Filtered shows fetched successfully"));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ShowDto>> getShowById(@PathVariable Long id) {
        return catalogService.getShowById(id)
                .map(show -> ResponseEntity.ok(ApiResponse.success(show, "Show found")))
                .orElse(ResponseEntity.status(404).body(ApiResponse.failure("Show not found with id: " + id)));
    }

    @GetMapping("/{id}/price-tiers")
    public ResponseEntity<ApiResponse<List<ShowPriceTierDto>>> getShowPriceTiers(@PathVariable Long id) {
        List<ShowPriceTierDto> tiers = catalogService.getShowPriceTiers(id);
        return ResponseEntity.ok(ApiResponse.success(tiers, "Price tiers fetched successfully"));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ShowDto>> createShow(@RequestBody Show show) {
        ShowDto saved = catalogService.saveShow(show);
        return ResponseEntity.ok(ApiResponse.success(saved, "Show created successfully"));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<ShowDto>> updateShow(@PathVariable Long id, @RequestBody Show show) {
        return catalogService.updateShow(id, show)
                .map(updated -> ResponseEntity.ok(ApiResponse.success(updated, "Show updated successfully")))
                .orElse(ResponseEntity.status(404).body(ApiResponse.failure("Show not found with id: " + id)));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Boolean>> cancelShow(@PathVariable Long id) {
        if (catalogService.cancelShow(id)) {
            return ResponseEntity.ok(ApiResponse.success(true, "Show cancelled successfully"));
        }
        return ResponseEntity.status(404).body(ApiResponse.failure("Show not found with id: " + id));
    }
}
