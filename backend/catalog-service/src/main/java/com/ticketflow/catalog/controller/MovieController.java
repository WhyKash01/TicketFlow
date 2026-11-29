package com.ticketflow.catalog.controller;

import com.ticketflow.catalog.model.Movie;
import com.ticketflow.catalog.service.CatalogService;
import com.ticketflow.common.dto.ApiResponse;
import com.ticketflow.common.dto.MovieDto;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/catalog/movies")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class MovieController {
    private final CatalogService catalogService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<MovieDto>>> getAllMovies() {
        return ResponseEntity.ok(ApiResponse.success(catalogService.getAllMovies(), "Fetched all movies successfully"));
    }

    @GetMapping("/trending")
    public ResponseEntity<ApiResponse<List<MovieDto>>> getTrendingMovies() {
        return ResponseEntity.ok(ApiResponse.success(catalogService.getTrendingMovies(), "Fetched trending movies"));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<MovieDto>> getMovieById(@PathVariable Long id) {
        return catalogService.getMovieById(id)
                .map(movie -> ResponseEntity.ok(ApiResponse.success(movie, "Movie found")))
                .orElse(ResponseEntity.status(404).body(ApiResponse.failure("Movie not found with id: " + id)));
    }

    @GetMapping("/search")
    public ResponseEntity<ApiResponse<List<MovieDto>>> searchMovies(@RequestParam String query) {
        return ResponseEntity.ok(ApiResponse.success(catalogService.searchMovies(query), "Search results"));
    }

    @GetMapping("/filter")
    public ResponseEntity<ApiResponse<Page<MovieDto>>> filterMovies(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String genre,
            @RequestParam(required = false) String language,
            @RequestParam(required = false) Boolean trending,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size,
            @RequestParam(defaultValue = "rating") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir) {
        Sort sort = sortDir.equalsIgnoreCase("asc")
                ? Sort.by(sortBy).ascending()
                : Sort.by(sortBy).descending();
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50), sort);
        Page<MovieDto> result = catalogService.filterMovies(query, genre, language, trending, pageable);
        return ResponseEntity.ok(ApiResponse.success(result, "Filtered movies fetched successfully"));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<MovieDto>> createMovie(@RequestBody Movie movie) {
        MovieDto saved = catalogService.saveMovie(movie);
        return ResponseEntity.ok(ApiResponse.success(saved, "Movie created successfully"));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<MovieDto>> updateMovie(@PathVariable Long id, @RequestBody Movie movie) {
        return catalogService.updateMovie(id, movie)
                .map(updated -> ResponseEntity.ok(ApiResponse.success(updated, "Movie updated successfully")))
                .orElse(ResponseEntity.status(404).body(ApiResponse.failure("Movie not found with id: " + id)));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Boolean>> deactivateMovie(@PathVariable Long id) {
        if (catalogService.deactivateMovie(id)) {
            return ResponseEntity.ok(ApiResponse.success(true, "Movie deactivated successfully"));
        }
        return ResponseEntity.status(404).body(ApiResponse.failure("Movie not found with id: " + id));
    }
}
