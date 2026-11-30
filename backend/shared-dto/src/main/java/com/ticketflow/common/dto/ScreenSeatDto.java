package com.ticketflow.common.dto;

import com.ticketflow.common.enums.SeatTier;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ScreenSeatDto {
    private Long id;
    private Long screenId;
    private String seatNumber;
    private String rowName;
    private Integer rowOrder;
    private Integer colIndex;
    private SeatTier defaultTier;
    private String tierLabel;
    private Double seatWidth;
    private String levelName;
    private Boolean hasWalkwayAfter;
    private Boolean isAccessible;
}
