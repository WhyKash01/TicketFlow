package com.ticketflow.catalog.model;

import com.fasterxml.jackson.annotation.JsonBackReference;
import com.ticketflow.common.enums.SeatTier;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "screen_seats", indexes = {
        @Index(name = "idx_screen_seat", columnList = "screen_id, rowOrder, colIndex")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ScreenSeat {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "screen_id", nullable = false)
    @JsonBackReference
    private Screen screen;

    @Column(nullable = false, length = 10)
    private String seatNumber; // "A1", "BA5"

    @Column(nullable = false, length = 5)
    private String rowName; // "A", "B", "BA"

    @Column(nullable = false)
    @Builder.Default
    private Integer rowOrder = 0; // Front -> Back index

    @Column(nullable = false)
    private Integer colIndex; // 1-indexed column

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private SeatTier defaultTier = SeatTier.GOLD;

    @Column(length = 40)
    private String tierLabel; // e.g. "Classic", "RoyalRecliner", "Balcony", "4DX"

    @Builder.Default
    private Double seatWidth = 1.0; // 1.0 standard, 1.5/2.0 recliner

    @Column(length = 20)
    @Builder.Default
    private String levelName = "MAIN"; // MAIN, LOWER, BALCONY

    @Builder.Default
    private Boolean hasWalkwayAfter = false;

    @Builder.Default
    private Boolean isAccessible = false; // Wheelchair friendly
}
