package com.ticketflow.catalog.config;

import com.ticketflow.catalog.model.Screen;
import com.ticketflow.catalog.model.ScreenSeat;
import com.ticketflow.common.enums.ScreenFormat;
import com.ticketflow.common.enums.SeatTier;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Generates physical ScreenSeat layouts for all 18 cinema hall architectures
 * (multiplex, PLF, 4D, luxury, single-screen with balcony, and drive-in).
 */
@Component
public class CinemaLayoutTemplateRegistry {

    public record LayoutMetadata(
            String id,
            String category,
            String displayName,
            ScreenFormat defaultFormat,
            String seatUnit,
            int totalRows,
            int seatsPerRow
    ) {}

    private static final List<LayoutMetadata> LAYOUTS = List.of(
            new LayoutMetadata("compact_multiplex", "multiplex", "Compact Multiplex", ScreenFormat.REGULAR_2D, "seat", 10, 14),
            new LayoutMetadata("standard_multiplex", "multiplex", "Standard Multiplex", ScreenFormat.REGULAR_2D, "seat", 14, 18),
            new LayoutMetadata("flagship_multiplex", "multiplex", "Flagship Multiplex", ScreenFormat.DOLBY_ATMOS, "seat", 18, 24),
            new LayoutMetadata("asymmetric_corner", "multiplex", "Asymmetric Corner Hall", ScreenFormat.REGULAR_2D, "seat", 12, 16),
            new LayoutMetadata("imax", "plf", "IMAX Laser PLF", ScreenFormat.IMAX_3D, "seat", 16, 26),
            new LayoutMetadata("pxl_epiq", "plf", "P[XL] / EPIQ PLF", ScreenFormat.IMAX_3D, "seat", 17, 24),
            new LayoutMetadata("dolby_atmos", "plf", "Dolby Atmos Signature", ScreenFormat.DOLBY_ATMOS, "seat", 15, 22),
            new LayoutMetadata("samsung_onyx", "plf", "Samsung Onyx LED", ScreenFormat.DOLBY_ATMOS, "seat", 11, 16),
            new LayoutMetadata("4dx", "4d", "4DX Motion Hall", ScreenFormat.FOUR_DX, "seat", 9, 16),
            new LayoutMetadata("mx4d", "4d", "MX4D Effects Hall", ScreenFormat.FOUR_DX, "seat", 8, 14),
            new LayoutMetadata("screenx_ice", "4d", "ScreenX / ICE 270°", ScreenFormat.FOUR_DX, "seat", 13, 20),
            new LayoutMetadata("directors_cut_luxe", "luxury", "Director's Cut / Luxe", ScreenFormat.DOLBY_ATMOS, "seat", 6, 10),
            new LayoutMetadata("inox_insignia", "luxury", "INOX Insignia Lounge", ScreenFormat.DOLBY_ATMOS, "seat", 6, 12),
            new LayoutMetadata("cinepolis_vip", "luxury", "Cinépolis VIP", ScreenFormat.DOLBY_ATMOS, "seat", 7, 12),
            new LayoutMetadata("pvr_playhouse", "luxury", "PVR Playhouse Kids", ScreenFormat.REGULAR_2D, "seat", 8, 12),
            new LayoutMetadata("classic_single_screen", "single_screen", "Classic Single Screen (Lower + Balcony)", ScreenFormat.REGULAR_2D, "seat", 30, 28),
            new LayoutMetadata("upgraded_single_screen", "single_screen", "Upgraded Single Screen + VIP Boxes", ScreenFormat.DOLBY_ATMOS, "seat", 22, 24),
            new LayoutMetadata("drive_in", "drive_in", "Open-Air Drive-In", ScreenFormat.REGULAR_2D, "car_bays", 8, 12)
    );

    public List<LayoutMetadata> getAllLayouts() {
        return LAYOUTS;
    }

    public LayoutMetadata getMetadata(String layoutId) {
        return LAYOUTS.stream()
                .filter(l -> l.id().equalsIgnoreCase(layoutId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown layoutCode: " + layoutId));
    }

    public List<ScreenSeat> buildSeatsForLayout(Screen screen, String layoutId) {
        return switch (layoutId) {
            case "compact_multiplex" -> buildCompactMultiplex(screen);
            case "standard_multiplex" -> buildStandardMultiplex(screen);
            case "flagship_multiplex" -> buildFlagshipMultiplex(screen);
            case "asymmetric_corner" -> buildAsymmetricCorner(screen);
            case "imax" -> buildImax(screen);
            case "pxl_epiq" -> buildPxlEpiq(screen);
            case "dolby_atmos" -> buildDolbyAtmos(screen);
            case "samsung_onyx" -> buildSamsungOnyx(screen);
            case "4dx" -> build4dx(screen);
            case "mx4d" -> buildMx4d(screen);
            case "screenx_ice" -> buildScreenXIce(screen);
            case "directors_cut_luxe" -> buildDirectorsCutLuxe(screen);
            case "inox_insignia" -> buildInoxInsignia(screen);
            case "cinepolis_vip" -> buildCinepolisVip(screen);
            case "pvr_playhouse" -> buildPvrPlayhouse(screen);
            case "classic_single_screen" -> buildClassicSingleScreen(screen);
            case "upgraded_single_screen" -> buildUpgradedSingleScreen(screen);
            case "drive_in" -> buildDriveIn(screen);
            default -> buildCompactMultiplex(screen);
        };
    }

    private List<ScreenSeat> buildCompactMultiplex(Screen screen) {
        List<String> rows = List.of("A", "B", "C", "D", "E", "F", "G", "H", "J", "K");
        List<ScreenSeat> list = new ArrayList<>();
        for (int r = 0; r < rows.size(); r++) {
            String row = rows.get(r);
            boolean isRecliner = row.equals("J") || row.equals("K");
            SeatTier tier = r < 3 ? SeatTier.SILVER : (isRecliner ? SeatTier.PLATINUM : SeatTier.GOLD);
            String label = r < 3 ? "Classic" : (isRecliner ? "Recliner" : "Prime");
            for (int c = 1; c <= 14; c++) {
                if (c == 7 || c == 8) continue; // aisleCols [7,8]
                if ((row.equals("A") || row.equals("B")) && (c <= 2)) continue; // entry:A-B:c1-2
                if (isRecliner && (c == 3 || c == 6 || c == 9 || c == 12)) continue; // recliner pairs with 1-col gaps
                list.add(seat(screen, row, r, c, tier, label, isRecliner ? 1.5 : 1.0, "MAIN", false, false));
            }
        }
        return list;
    }

    private List<ScreenSeat> buildStandardMultiplex(Screen screen) {
        List<String> rows = letters('A', 'N'); // 14 rows
        List<ScreenSeat> list = new ArrayList<>();
        for (int r = 0; r < rows.size(); r++) {
            String row = rows.get(r);
            boolean isRecliner = row.equals("N");
            SeatTier tier = r < 5 ? SeatTier.SILVER : (r < 13 ? SeatTier.GOLD : SeatTier.PLATINUM);
            String label = r < 3 ? "Classic" : (r < 5 ? "ClassicPlus" : (r < 11 ? "Prime" : (r < 13 ? "PrimePlus" : "Recliner")));
            boolean walkway = row.equals("E");
            for (int c = 1; c <= 18; c++) {
                if (c == 5 || c == 14) continue;
                boolean accessible = row.equals("F") && (c <= 2 || c >= 17);
                if (isRecliner && c % 2 == 0) continue; // wide recliner pairs
                list.add(seat(screen, row, r, c, tier, label, isRecliner ? 1.5 : 1.0, "MAIN", walkway, accessible));
            }
        }
        return list;
    }

    private List<ScreenSeat> buildFlagshipMultiplex(Screen screen) {
        List<String> rows = letters('A', 'R'); // 18 rows
        List<ScreenSeat> list = new ArrayList<>();
        for (int r = 0; r < rows.size(); r++) {
            String row = rows.get(r);
            boolean isRecliner = row.equals("Q") || row.equals("R");
            SeatTier tier = r < 4 ? SeatTier.SILVER : (r < 12 ? SeatTier.GOLD : SeatTier.PLATINUM);
            String label = r < 4 ? "Executive" : (r < 12 ? "Club" : (r < 16 ? "Royal" : "RoyalRecliner"));
            boolean walkway = row.equals("D");
            for (int c = 1; c <= 24; c++) {
                if (c == 6 || c == 19) continue;
                if ((row.equals("A") || row.equals("B")) && (c <= 3 || c >= 22)) continue; // exit void
                if (row.equals("R") && c >= 11 && c <= 14) continue; // projection booth
                list.add(seat(screen, row, r, c, tier, label, isRecliner ? 1.5 : 1.0, "MAIN", walkway, false));
            }
        }
        return list;
    }

    private List<ScreenSeat> buildAsymmetricCorner(Screen screen) {
        List<String> rows = letters('A', 'L'); // 12 rows
        List<ScreenSeat> list = new ArrayList<>();
        for (int r = 0; r < rows.size(); r++) {
            String row = rows.get(r);
            SeatTier tier = r < 3 ? SeatTier.SILVER : (r < 10 ? SeatTier.GOLD : SeatTier.PLATINUM);
            String label = r < 3 ? "Classic" : (r < 10 ? "Prime" : "PrimePlus");
            for (int c = 1; c <= 16; c++) {
                if (c == 11) continue;
                if (r < 4 && c >= 14) continue; // diagonal_ramp:A-D:c14-16
                list.add(seat(screen, row, r, c, tier, label, 1.0, "MAIN", false, false));
            }
        }
        return list;
    }

    private List<ScreenSeat> buildImax(Screen screen) {
        List<String> rows = List.of("A", "B", "C", "D", "E", "F", "G", "H", "J", "K", "L", "M", "N", "P", "Q", "R");
        List<ScreenSeat> list = new ArrayList<>();
        for (int r = 0; r < rows.size(); r++) {
            String row = rows.get(r);
            boolean isRecliner = row.equals("P") || row.equals("Q") || row.equals("R");
            SeatTier tier = r < 3 ? SeatTier.SILVER : (r < 10 ? SeatTier.GOLD : SeatTier.PLATINUM);
            String label = r < 3 ? "Classic" : (r < 9 ? "Prime" : (r < 13 ? "PrimePlus" : "Recliner"));
            for (int c = 1; c <= 26; c++) {
                if (c == 1 || c == 7 || c == 20 || c == 26) continue;
                if (r < 3 && (c <= 3 || c >= 24)) continue; // taper
                boolean accessible = row.equals("D") && c >= 10 && c <= 17 && c % 2 == 0;
                list.add(seat(screen, row, r, c, tier, label, isRecliner ? 1.5 : 1.0, "MAIN", false, accessible));
            }
        }
        return list;
    }

    private List<ScreenSeat> buildPxlEpiq(Screen screen) {
        List<String> rows = letters('A', 'Q'); // 17 rows
        List<ScreenSeat> list = new ArrayList<>();
        for (int r = 0; r < rows.size(); r++) {
            String row = rows.get(r);
            boolean isRecliner = row.equals("P") || row.equals("Q");
            SeatTier tier = r < 4 ? SeatTier.SILVER : (r < 12 ? SeatTier.GOLD : SeatTier.PLATINUM);
            String label = r < 4 ? "Classic" : (r < 12 ? "Prime" : (r < 15 ? "PrimePlus" : "Recliner"));
            boolean walkway = row.equals("D");
            for (int c = 1; c <= 24; c++) {
                if (c == 6 || c == 19) continue;
                if (isRecliner && (c <= 2 || c >= 23)) continue; // speaker voids
                list.add(seat(screen, row, r, c, tier, label, isRecliner ? 1.5 : 1.0, "MAIN", walkway, false));
            }
        }
        return list;
    }

    private List<ScreenSeat> buildDolbyAtmos(Screen screen) {
        List<String> rows = letters('A', 'O'); // 15 rows
        List<ScreenSeat> list = new ArrayList<>();
        for (int r = 0; r < rows.size(); r++) {
            String row = rows.get(r);
            boolean isRecliner = row.equals("N") || row.equals("O");
            for (int c = 1; c <= 22; c++) {
                if (c == 5 || c == 18) continue;
                if (r < 2 && (c <= 2 || c >= 21)) continue; // acoustic taper
                boolean isSweetSpot = (r >= 10 && r <= 12) || (r >= 6 && r <= 11 && c >= 6 && c <= 17);
                SeatTier tier = r < 3 ? SeatTier.SILVER : ((isSweetSpot || isRecliner) ? SeatTier.PLATINUM : SeatTier.GOLD);
                String label = r < 3 ? "Classic" : (isRecliner ? "Recliner" : (isSweetSpot ? "PicturePerfect" : "Prime"));
                list.add(seat(screen, row, r, c, tier, label, isRecliner ? 1.5 : 1.0, "MAIN", false, false));
            }
        }
        return list;
    }

    private List<ScreenSeat> buildSamsungOnyx(Screen screen) {
        List<String> rows = letters('A', 'K'); // 11 rows
        List<ScreenSeat> list = new ArrayList<>();
        for (int r = 0; r < rows.size(); r++) {
            String row = rows.get(r);
            boolean isRecliner = row.equals("J") || row.equals("K");
            SeatTier tier = r < 6 ? SeatTier.GOLD : SeatTier.PLATINUM;
            String label = r < 6 ? "Prime" : (r < 9 ? "PrimePlus" : "Recliner");
            for (int c = 1; c <= 16; c++) {
                if (c == 8 || c == 9) continue;
                list.add(seat(screen, row, r, c, tier, label, isRecliner ? 1.5 : 1.0, "MAIN", false, false));
            }
        }
        return list;
    }

    private List<ScreenSeat> build4dx(Screen screen) {
        List<String> rows = letters('A', 'I'); // 9 rows
        List<ScreenSeat> list = new ArrayList<>();
        for (int r = 0; r < rows.size(); r++) {
            String row = rows.get(r);
            for (int c = 1; c <= 16; c++) {
                if (c == 5 || c == 12) continue; // strict 4-seat pods: 1-4, 6-11(or 6-9), 13-16
                if (c == 10 || c == 11) continue; // keep center pod strictly 4 seats (6-9)
                list.add(seat(screen, row, r, c, SeatTier.PLATINUM, "4DX", 1.25, "MAIN", false, false));
            }
        }
        return list;
    }

    private List<ScreenSeat> buildMx4d(Screen screen) {
        List<String> rows = letters('A', 'H'); // 8 rows
        List<ScreenSeat> list = new ArrayList<>();
        for (int r = 0; r < rows.size(); r++) {
            String row = rows.get(r);
            for (int c = 1; c <= 14; c++) {
                if (c == 1 || c == 14) continue; // side_fx_nozzles
                if (c == 7 || c == 8) continue;
                list.add(seat(screen, row, r, c, SeatTier.PLATINUM, "MX4D", 1.25, "MAIN", false, false));
            }
        }
        return list;
    }

    private List<ScreenSeat> buildScreenXIce(Screen screen) {
        List<String> rows = letters('A', 'M'); // 13 rows
        List<ScreenSeat> list = new ArrayList<>();
        for (int r = 0; r < rows.size(); r++) {
            String row = rows.get(r);
            boolean isRecliner = row.equals("L") || row.equals("M");
            SeatTier tier = r < 3 ? SeatTier.SILVER : (r < 9 ? SeatTier.GOLD : SeatTier.PLATINUM);
            String label = r < 3 ? "Classic" : (r < 9 ? "Prime" : (r < 11 ? "PrimePlus" : "Recliner"));
            for (int c = 1; c <= 20; c++) {
                if (c <= 2 || c >= 19) continue; // side screen buffer
                if (c == 6 || c == 15) continue;
                list.add(seat(screen, row, r, c, tier, label, isRecliner ? 1.5 : 1.0, "MAIN", false, false));
            }
        }
        return list;
    }

    private List<ScreenSeat> buildDirectorsCutLuxe(Screen screen) {
        List<String> rows = letters('A', 'F'); // 6 rows
        List<ScreenSeat> list = new ArrayList<>();
        for (int r = 0; r < rows.size(); r++) {
            String row = rows.get(r);
            for (int c = 1; c <= 10; c++) {
                if (c == 3 || c == 8) continue; // aisle
                if (c == 6) continue; // 1-col table gap between center 2-seat pods
                list.add(seat(screen, row, r, c, SeatTier.PLATINUM, "LuxeRecliner", 1.75, "MAIN", false, false));
            }
        }
        return list;
    }

    private List<ScreenSeat> buildInoxInsignia(Screen screen) {
        List<String> rows = letters('A', 'F'); // 6 rows
        List<ScreenSeat> list = new ArrayList<>();
        for (int r = 0; r < rows.size(); r++) {
            String row = rows.get(r);
            String label = row.equals("F") ? "InsigniaLounger" : "InsigniaRecliner";
            for (int c = 1; c <= 12; c++) {
                if (c == 6 || c == 7) continue;
                if (row.equals("A") && c <= 2) continue; // lounge entry
                list.add(seat(screen, row, r, c, SeatTier.PLATINUM, label, 1.75, "MAIN", false, false));
            }
        }
        return list;
    }

    private List<ScreenSeat> buildCinepolisVip(Screen screen) {
        List<String> rows = letters('A', 'G'); // 7 rows
        List<ScreenSeat> list = new ArrayList<>();
        for (int r = 0; r < rows.size(); r++) {
            String row = rows.get(r);
            for (int c = 1; c <= 12; c++) {
                if (c == 4 || c == 9) continue; // 2-4-2 pods
                boolean accessible = row.equals("A") && (c == 5 || c == 6);
                list.add(seat(screen, row, r, c, SeatTier.PLATINUM, "VIPRecliner", 1.6, "MAIN", false, accessible));
            }
        }
        return list;
    }

    private List<ScreenSeat> buildPvrPlayhouse(Screen screen) {
        List<String> rows = letters('A', 'H'); // 8 rows
        List<ScreenSeat> list = new ArrayList<>();
        for (int r = 0; r < rows.size(); r++) {
            String row = rows.get(r);
            boolean isBeanbag = r < 2;
            boolean isParent = r >= 6;
            SeatTier tier = isBeanbag ? SeatTier.SILVER : (isParent ? SeatTier.PLATINUM : SeatTier.GOLD);
            String label = isBeanbag ? "Beanbag" : (isParent ? "ParentRecliner" : "KidsSofa");
            for (int c = 1; c <= 12; c++) {
                if (c == 6 || c == 7) continue;
                if (r < 4 && c <= 3) continue; // slide_playzone:A-D:c1-3
                if (isBeanbag && c % 2 == 0) continue; // front wide beanbags
                list.add(seat(screen, row, r, c, tier, label, isBeanbag ? 1.8 : (isParent ? 1.5 : 1.25), "MAIN", false, false));
            }
        }
        return list;
    }

    private List<ScreenSeat> buildClassicSingleScreen(Screen screen) {
        List<ScreenSeat> list = new ArrayList<>();
        List<String> lowerRows = new ArrayList<>(letters('A', 'H'));
        lowerRows.addAll(letters('J', 'T')); // 19 rows
        int order = 0;
        for (String row : lowerRows) {
            boolean isStalls = row.compareTo("H") <= 0;
            SeatTier tier = isStalls ? SeatTier.SILVER : SeatTier.GOLD;
            String label = isStalls ? "Stalls" : "DressCircle";
            boolean walkway = row.equals("H");
            for (int c = 1; c <= 28; c++) {
                if (c == 7 || c == 22) continue;
                if (isStalls && (c == 14 || c == 15)) continue; // stallsExtra
                list.add(seat(screen, row, order, c, tier, label, 1.0, "LOWER", walkway, false));
            }
            order++;
        }
        List<String> balconyRows = List.of("BA", "BB", "BC", "BD", "BE", "BF", "BG", "BH", "BJ", "BK");
        for (String row : balconyRows) {
            for (int c = 1; c <= 26; c++) {
                if (c == 7 || c == 22) continue;
                if (row.equals("BK") && c >= 11 && c <= 16) continue; // balcony booth
                list.add(seat(screen, row, order, c, SeatTier.PLATINUM, "Balcony", 1.0, "BALCONY", false, false));
            }
            order++;
        }
        return list;
    }

    private List<ScreenSeat> buildUpgradedSingleScreen(Screen screen) {
        List<String> rows = letters('A', 'W'); // 23 rows -> use 22 (skip I)
        rows = rows.stream().filter(r -> !r.equals("I")).toList();
        List<ScreenSeat> list = new ArrayList<>();
        for (int r = 0; r < rows.size(); r++) {
            String row = rows.get(r);
            boolean isVipBox = row.equals("V") || row.equals("W");
            SeatTier tier = r < 7 ? SeatTier.SILVER : (r < 16 ? SeatTier.GOLD : SeatTier.PLATINUM);
            String label = r < 7 ? "Silver" : (r < 16 ? "Gold" : (isVipBox ? "VIPBox" : "Platinum"));
            boolean walkway = row.equals("G") || row.equals("P");
            for (int c = 1; c <= 24; c++) {
                if (c == 6 || c == 19) continue;
                if (isVipBox && (c == 12 || c == 13)) continue; // enclosed box partition
                list.add(seat(screen, row, r, c, tier, label, isVipBox ? 1.5 : 1.0, "MAIN", walkway, false));
            }
        }
        return list;
    }

    private List<ScreenSeat> buildDriveIn(Screen screen) {
        List<String> rows = letters('A', 'H'); // 8 rows
        List<ScreenSeat> list = new ArrayList<>();
        for (int r = 0; r < rows.size(); r++) {
            String row = rows.get(r);
            SeatTier tier = r < 3 ? SeatTier.SILVER : (r < 6 ? SeatTier.GOLD : SeatTier.PLATINUM);
            String label = r < 3 ? "FrontBay" : (r < 6 ? "MidBay" : "SUVBay");
            boolean walkway = row.equals("B") || row.equals("D") || row.equals("F");
            for (int c = 1; c <= 12; c++) {
                if (row.equals("H") && (c == 6 || c == 7)) continue; // projection_tower
                list.add(seat(screen, row, r, c, tier, label, 1.5, "MAIN", walkway, false));
            }
        }
        return list;
    }

    private ScreenSeat seat(
            Screen screen,
            String rowName,
            int rowOrder,
            int colIndex,
            SeatTier tier,
            String tierLabel,
            double seatWidth,
            String levelName,
            boolean hasWalkwayAfter,
            boolean isAccessible) {
        return ScreenSeat.builder()
                .screen(screen)
                .seatNumber(rowName + colIndex)
                .rowName(rowName)
                .rowOrder(rowOrder)
                .colIndex(colIndex)
                .defaultTier(tier)
                .tierLabel(tierLabel)
                .seatWidth(seatWidth)
                .levelName(levelName)
                .hasWalkwayAfter(hasWalkwayAfter)
                .isAccessible(isAccessible)
                .build();
    }

    private List<String> letters(char from, char to) {
        List<String> list = new ArrayList<>();
        for (char c = from; c <= to; c++) {
            list.add(String.valueOf(c));
        }
        return list;
    }
}
