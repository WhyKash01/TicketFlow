package com.ticketflow.catalog.controller;

import com.ticketflow.catalog.config.CinemaLayoutTemplateRegistry;
import com.ticketflow.catalog.model.Screen;
import com.ticketflow.catalog.model.Theatre;
import com.ticketflow.catalog.service.CatalogService;
import com.ticketflow.common.dto.ApiResponse;
import com.ticketflow.common.dto.ScreenDto;
import com.ticketflow.common.dto.ScreenSeatDto;
import com.ticketflow.common.dto.TheatreDto;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/catalog/theatres")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class TheatreController {
    private final CatalogService catalogService;
    private final CinemaLayoutTemplateRegistry layoutRegistry;

    @GetMapping("/layouts")
    public ResponseEntity<ApiResponse<List<CinemaLayoutTemplateRegistry.LayoutMetadata>>> getAvailableLayouts() {
        return ResponseEntity.ok(ApiResponse.success(layoutRegistry.getAllLayouts(), "All 18 cinema layouts retrieved"));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<TheatreDto>>> getTheatres(@RequestParam(required = false) String city) {
        List<TheatreDto> theatres = (city != null && !city.isBlank())
                ? catalogService.getTheatresByCity(city)
                : catalogService.getTheatresByCity("Mumbai");
        return ResponseEntity.ok(ApiResponse.success(theatres, "Theatres fetched successfully"));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<TheatreDto>> createTheatre(@RequestBody Theatre theatre) {
        TheatreDto saved = catalogService.saveTheatre(theatre);
        return ResponseEntity.ok(ApiResponse.success(saved, "Theatre created successfully"));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<TheatreDto>> updateTheatre(@PathVariable Long id, @RequestBody Theatre theatre) {
        return catalogService.updateTheatre(id, theatre)
                .map(updated -> ResponseEntity.ok(ApiResponse.success(updated, "Theatre updated successfully")))
                .orElse(ResponseEntity.status(404).body(ApiResponse.failure("Theatre not found with id: " + id)));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Boolean>> deactivateTheatre(@PathVariable Long id) {
        if (catalogService.deactivateTheatre(id)) {
            return ResponseEntity.ok(ApiResponse.success(true, "Theatre deactivated successfully"));
        }
        return ResponseEntity.status(404).body(ApiResponse.failure("Theatre not found with id: " + id));
    }

    @GetMapping("/{theatreId}/screens")
    public ResponseEntity<ApiResponse<List<ScreenDto>>> getScreensByTheatre(@PathVariable Long theatreId) {
        List<ScreenDto> screens = catalogService.getScreensByTheatreId(theatreId);
        return ResponseEntity.ok(ApiResponse.success(screens, "Screens fetched successfully"));
    }

    @PostMapping("/{theatreId}/screens")
    public ResponseEntity<ApiResponse<ScreenDto>> addScreenToTheatre(
            @PathVariable Long theatreId,
            @RequestBody Screen screen) {
        try {
            ScreenDto created = catalogService.addScreenToTheatre(theatreId, screen);
            return ResponseEntity.ok(ApiResponse.success(created, "Screen and seat layout created successfully"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(ApiResponse.failure(e.getMessage()));
        }
    }

    @GetMapping("/screens/{screenId}")
    public ResponseEntity<ApiResponse<ScreenDto>> getScreenById(@PathVariable Long screenId) {
        return catalogService.getScreenById(screenId)
                .map(screen -> ResponseEntity.ok(ApiResponse.success(screen, "Screen details fetched")))
                .orElse(ResponseEntity.status(404).body(ApiResponse.failure("Screen not found with id: " + screenId)));
    }

    @GetMapping("/screens/{screenId}/seats")
    public ResponseEntity<ApiResponse<List<ScreenSeatDto>>> getScreenSeats(@PathVariable Long screenId) {
        List<ScreenSeatDto> seats = catalogService.getScreenSeats(screenId);
        return ResponseEntity.ok(ApiResponse.success(seats, "Screen seats layout fetched successfully"));
    }
}
