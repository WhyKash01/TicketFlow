package com.ticketflow.common.dto;

import com.ticketflow.common.enums.SeatTier;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ShowPriceTierDto {
    private Long id;
    private SeatTier tier;
    private BigDecimal price;
}
