package com.railwayBooking.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.railwayBooking.DTO.AllocationResult;
import com.railwayBooking.DTO.BerthSlotDTO;
import com.railwayBooking.DTO.CoachMapDTO;
import com.railwayBooking.Entity.PassengerAllocation;
import com.railwayBooking.Entity.Reservation;

/**
 * Allocates realistic Indian Railways berths across SL, 3A, 2A, 1A, and CC coaches
 * with AI senior citizen Lower-Berth priority and same-bay family grouping.
 */
@Service
public class BerthAllocationService {

    public static final int DEFAULT_COACHES_PER_CLASS = 4;

    public record PassengerSpec(String name, Integer age, String gender, String preference) {
    }

    public String getCoachPrefix(String coachClass) {
        return switch (normalizeClass(coachClass)) {
            case "3A" -> "B";
            case "2A" -> "A";
            case "1A" -> "H";
            case "CC" -> "C";
            default -> "S";
        };
    }

    public int getBerthsPerCoach(String coachClass) {
        return switch (normalizeClass(coachClass)) {
            case "3A" -> 64;
            case "2A" -> 48;
            case "1A" -> 24;
            case "CC" -> 78;
            default -> 72; // SL
        };
    }

    public int getBaySize(String coachClass) {
        return switch (normalizeClass(coachClass)) {
            case "2A" -> 6;
            case "1A" -> 4;
            case "CC" -> 5;
            default -> 8; // SL and 3A
        };
    }

    public String getBerthTypeForNumber(String coachClass, int berthNumber) {
        String cls = normalizeClass(coachClass);
        int pos;
        return switch (cls) {
            case "CC" -> {
                pos = ((berthNumber - 1) % 5) + 1; // 3+2 row: 1(W), 2(M), 3(A) | 4(A), 5(W)
                yield switch (pos) {
                    case 1, 5 -> "WINDOW";
                    case 2 -> "MIDDLE";
                    default -> "AISLE";
                };
            }
            case "1A" -> {
                pos = ((berthNumber - 1) % 4) + 1;
                yield (pos == 1 || pos == 3) ? "LOWER" : "UPPER";
            }
            case "2A" -> {
                pos = ((berthNumber - 1) % 6) + 1;
                yield switch (pos) {
                    case 1, 3 -> "LOWER";
                    case 2, 4 -> "UPPER";
                    case 5 -> "SIDE_LOWER";
                    default -> "SIDE_UPPER";
                };
            }
            default -> {
                // SL and 3A: 8-berth bay
                pos = ((berthNumber - 1) % 8) + 1;
                yield switch (pos) {
                    case 1, 4 -> "LOWER";
                    case 2, 5 -> "MIDDLE";
                    case 3, 6 -> "UPPER";
                    case 7 -> "SIDE_LOWER";
                    default -> "SIDE_UPPER";
                };
            }
        };
    }

    public AllocationResult allocateBerth(
            String coachClass,
            String preference,
            Integer passengerAge,
            Set<String> occupiedBerths) {
        List<AllocationResult> list = allocateGroup(
                coachClass,
                List.of(new PassengerSpec("Passenger", passengerAge, "M", preference)),
                occupiedBerths);
        return list.isEmpty() ? null : list.get(0);
    }

    /**
     * Allocates a group of passengers. Prioritizes seniors (age >= 60) for Lower Berths
     * and tries to keep multi-passenger families in the same bay/coach.
     */
    public List<AllocationResult> allocateGroup(
            String coachClass,
            List<PassengerSpec> passengers,
            Set<String> occupiedBerths) {
        String cls = normalizeClass(coachClass);
        int perCoach = getBerthsPerCoach(cls);
        int baySize = getBaySize(cls);
        String prefix = getCoachPrefix(cls);
        Set<String> used = occupiedBerths != null ? occupiedBerths : new LinkedHashSet<>();

        List<Integer> orderedIndices = new ArrayList<>();
        for (int i = 0; i < passengers.size(); i++) {
            orderedIndices.add(i);
        }
        // Seniors (age >= 60) get first pick of LOWER berths
        orderedIndices.sort((a, b) -> {
            int ageA = passengers.get(a).age() != null ? passengers.get(a).age() : 30;
            int ageB = passengers.get(b).age() != null ? passengers.get(b).age() : 30;
            boolean senA = ageA >= 60;
            boolean senB = ageB >= 60;
            if (senA != senB) {
                return senA ? -1 : 1;
            }
            return Integer.compare(a, b);
        });

        AllocationResult[] assigned = new AllocationResult[passengers.size()];

        // Attempt same-bay clustering when booking multiple passengers together
        int preferredCoachIdx = -1;
        int preferredBay = -1;
        if (passengers.size() > 1) {
            outer:
            for (int c = 1; c <= DEFAULT_COACHES_PER_CLASS; c++) {
                String coach = prefix + c;
                int totalBays = (int) Math.ceil((double) perCoach / baySize);
                for (int bay = 0; bay < totalBays; bay++) {
                    int freeInBay = 0;
                    int start = bay * baySize + 1;
                    int end = Math.min(perCoach, start + baySize - 1);
                    for (int b = start; b <= end; b++) {
                        if (!used.contains(coach + "-" + b)) {
                            freeInBay++;
                        }
                    }
                    if (freeInBay >= passengers.size()) {
                        preferredCoachIdx = c;
                        preferredBay = bay;
                        break outer;
                    }
                }
            }
        }

        for (int idx : orderedIndices) {
            PassengerSpec spec = passengers.get(idx);
            String desired = resolvePreference(cls, spec.preference(), spec.age());

            AllocationResult pick = null;
            // 1. Try clustered bay first if found
            if (preferredCoachIdx > 0 && preferredBay >= 0) {
                pick = findInBay(cls, prefix + preferredCoachIdx, preferredBay, baySize, perCoach, desired, used);
            }
            // 2. Try desired preference across all coaches
            if (pick == null) {
                pick = findAcrossCoaches(cls, prefix, perCoach, desired, used);
            }
            // 3. Fallback across ergonomic preference order
            if (pick == null) {
                for (String fallbackType : fallbackOrder(cls, desired)) {
                    pick = findAcrossCoaches(cls, prefix, perCoach, fallbackType, used);
                    if (pick != null) {
                        break;
                    }
                }
            }
            // 4. Final sweep for any free berth
            if (pick == null) {
                pick = findAnyFree(cls, prefix, perCoach, used);
            }
            if (pick == null) {
                return Collections.emptyList();
            }
            used.add(pick.key());
            assigned[idx] = pick;
        }

        return List.of(assigned);
    }

    public Set<String> collectOccupiedBerths(List<Reservation> activeReservations) {
        Set<String> occupied = new LinkedHashSet<>();
        if (activeReservations == null) {
            return occupied;
        }
        for (Reservation r : activeReservations) {
            if (r.getPassengers() != null && !r.getPassengers().isEmpty()) {
                for (PassengerAllocation pa : r.getPassengers()) {
                    if (!"CANCELLED".equalsIgnoreCase(pa.getPassengerStatus())
                            && pa.getCoachNumber() != null
                            && pa.getBerthNumber() != null
                            && isNumeric(pa.getBerthNumber())) {
                        occupied.add(pa.getCoachNumber().trim() + "-" + pa.getBerthNumber().trim());
                    }
                }
            } else if (r.getCoachNumber() != null && r.getBerthNumber() != null) {
                for (String num : r.getBerthNumber().split(",")) {
                    String clean = num.trim();
                    if (isNumeric(clean)) {
                        occupied.add(r.getCoachNumber().trim() + "-" + clean);
                    }
                }
            }
        }
        return occupied;
    }

    public CoachMapDTO buildCoachMap(
            String trainNumber,
            LocalDate journeyDate,
            String coachClass,
            List<Reservation> activeReservations) {
        String cls = normalizeClass(coachClass);
        String prefix = getCoachPrefix(cls);
        int perCoach = getBerthsPerCoach(cls);
        int baySize = getBaySize(cls);
        Set<String> occupied = collectOccupiedBerths(activeReservations);

        List<String> coachNumbers = new ArrayList<>();
        List<BerthSlotDTO> slots = new ArrayList<>();
        int occupiedCount = 0;

        // Expose first 2 coaches by default, expanding dynamically if higher coaches have occupied berths
        int coachesToShow = 2;
        for (int c = 3; c <= DEFAULT_COACHES_PER_CLASS; c++) {
            String coach = prefix + c + "-";
            if (occupied.stream().anyMatch(k -> k.startsWith(coach))) {
                coachesToShow = c;
            }
        }
        for (int c = 1; c <= coachesToShow; c++) {
            String coach = prefix + c;
            coachNumbers.add(coach);
            for (int b = 1; b <= perCoach; b++) {
                String type = getBerthTypeForNumber(cls, b);
                int bay = ((b - 1) / baySize) + 1;
                boolean isOccupied = occupied.contains(coach + "-" + b);
                if (isOccupied) {
                    occupiedCount++;
                }
                boolean seniorFriendly = "LOWER".equals(type) || "SIDE_LOWER".equals(type) || "WINDOW".equals(type);
                slots.add(new BerthSlotDTO(coach, b, type, bay, isOccupied, seniorFriendly));
            }
        }

        CoachMapDTO dto = new CoachMapDTO();
        dto.setTrainNumber(trainNumber);
        dto.setJourneyDate(journeyDate != null ? journeyDate.toString() : LocalDate.now().plusDays(1).toString());
        dto.setCoachClass(cls);
        dto.setCoachPrefix(prefix);
        dto.setBerthsPerCoach(perCoach);
        dto.setBaySize(baySize);
        dto.setCoachNumbers(coachNumbers);
        dto.setBerths(slots);
        dto.setOccupiedCount(occupiedCount);
        dto.setTotalCapacity(coachesToShow * perCoach);
        return dto;
    }

    public String normalizeClass(String coachClass) {
        if (coachClass == null || coachClass.isBlank()) {
            return "SL";
        }
        return switch (coachClass.trim().toUpperCase()) {
            case "3A", "2A", "1A", "CC", "SL" -> coachClass.trim().toUpperCase();
            default -> "SL";
        };
    }

    private AllocationResult findInBay(
            String cls, String coach, int bay, int baySize, int perCoach, String desiredType, Set<String> used) {
        int start = bay * baySize + 1;
        int end = Math.min(perCoach, start + baySize - 1);
        for (int b = start; b <= end; b++) {
            String key = coach + "-" + b;
            String actualType = getBerthTypeForNumber(cls, b);
            if (!used.contains(key) && actualType.equalsIgnoreCase(desiredType)) {
                return new AllocationResult(coach, String.valueOf(b), actualType);
            }
        }
        for (int b = start; b <= end; b++) {
            String key = coach + "-" + b;
            if (!used.contains(key)) {
                return new AllocationResult(coach, String.valueOf(b), getBerthTypeForNumber(cls, b));
            }
        }
        return null;
    }

    private AllocationResult findAcrossCoaches(
            String cls, String prefix, int perCoach, String targetType, Set<String> used) {
        for (int c = 1; c <= DEFAULT_COACHES_PER_CLASS; c++) {
            String coach = prefix + c;
            for (int b = 1; b <= perCoach; b++) {
                String key = coach + "-" + b;
                String actualType = getBerthTypeForNumber(cls, b);
                if (!used.contains(key) && actualType.equalsIgnoreCase(targetType)) {
                    return new AllocationResult(coach, String.valueOf(b), actualType);
                }
            }
        }
        return null;
    }

    private AllocationResult findAnyFree(String cls, String prefix, int perCoach, Set<String> used) {
        for (int c = 1; c <= DEFAULT_COACHES_PER_CLASS; c++) {
            String coach = prefix + c;
            for (int b = 1; b <= perCoach; b++) {
                String key = coach + "-" + b;
                if (!used.contains(key)) {
                    return new AllocationResult(coach, String.valueOf(b), getBerthTypeForNumber(cls, b));
                }
            }
        }
        return null;
    }

    private String resolvePreference(String cls, String rawPref, Integer age) {
        if ("CC".equals(cls)) {
            if (rawPref != null && rawPref.trim().equalsIgnoreCase("AISLE")) {
                return "AISLE";
            }
            return "WINDOW";
        }
        if (rawPref != null && !rawPref.isBlank() && !"NO_PREF".equalsIgnoreCase(rawPref)) {
            String clean = rawPref.trim().toUpperCase();
            if ("1A".equals(cls) && !"LOWER".equals(clean) && !"UPPER".equals(clean)) {
                return "LOWER";
            }
            if ("2A".equals(cls) && "MIDDLE".equals(clean)) {
                return "LOWER";
            }
            return clean;
        }
        if (age != null && age >= 60) {
            return "LOWER";
        }
        return "LOWER";
    }

    private List<String> fallbackOrder(String cls, String desired) {
        if ("CC".equals(cls)) {
            return List.of("WINDOW", "AISLE", "MIDDLE");
        }
        if ("1A".equals(cls)) {
            return List.of("LOWER", "UPPER");
        }
        if ("2A".equals(cls)) {
            return List.of("LOWER", "SIDE_LOWER", "UPPER", "SIDE_UPPER");
        }
        List<String> order = new ArrayList<>(List.of("LOWER", "SIDE_LOWER", "MIDDLE", "UPPER", "SIDE_UPPER"));
        order.remove(desired);
        return order;
    }

    private boolean isNumeric(String val) {
        if (val == null || val.isBlank()) return false;
        for (int i = 0; i < val.length(); i++) {
            if (!Character.isDigit(val.charAt(i))) return false;
        }
        return true;
    }
}
