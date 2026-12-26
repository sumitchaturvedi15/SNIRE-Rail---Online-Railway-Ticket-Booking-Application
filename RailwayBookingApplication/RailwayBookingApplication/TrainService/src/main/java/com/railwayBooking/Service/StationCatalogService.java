package com.railwayBooking.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

import com.railwayBooking.DTO.StationSuggestionDTO;
import com.railwayBooking.Entity.Train;

/**
 * Resolves Indian Railways station names, station codes (e.g. JBP <-> Jabalpur, KTE <-> Katni),
 * ordered route stops across source + intermediateStations + destination, and smart station suggestions.
 */
@Service
public class StationCatalogService {

    private static final Pattern CODE_IN_PARENS = Pattern.compile("\\(([A-Za-z0-9]{2,6})\\)");

    private static final Map<String, String> CODE_TO_CANONICAL = new LinkedHashMap<>();
    private static final Map<String, String> CANONICAL_TO_CODE = new LinkedHashMap<>();

    static {
        registerAlias("Jabalpur", "JBP");
        registerAlias("Katni", "KTE");
        registerAlias("Katni South", "KTES");
        registerAlias("Katni Murwara", "KMZ");
        registerAlias("Singrauli", "SGRL");
        registerAlias("Dhanbad", "DHN");
        registerAlias("New Delhi", "NDLS");
        registerAlias("Mumbai Central", "MMCT", "BCT");
        registerAlias("Mumbai CSMT", "CSMT", "CST");
        registerAlias("Ahmedabad Junction", "ADI");
        registerAlias("Pune Junction", "PUNE");
        registerAlias("Howrah", "HWH");
        registerAlias("Kolkata", "KOAA", "SDAH");
        registerAlias("Bhopal", "BPL");
        registerAlias("Rani Kamalapati", "RKMP");
        registerAlias("Varanasi", "BSB");
        registerAlias("Bengaluru", "SBC");
        registerAlias("Chennai", "MAS");
        registerAlias("Secunderabad", "SC");
        registerAlias("Nagpur", "NGP");
        registerAlias("Surat", "ST");
        registerAlias("Vadodara", "BRC");
        registerAlias("Kota", "KOTA");
        registerAlias("Kanpur Central", "CNB");
        registerAlias("Prayagraj", "PRYJ", "ALD");
        registerAlias("Agra Cantt", "AGC");
        registerAlias("Gwalior", "GWL");
        registerAlias("Jhansi", "VGLJ", "JHS");
        registerAlias("Vijayawada", "BZA");
        registerAlias("Visakhapatnam", "VSKP");
        registerAlias("Bhubaneswar", "BBS");
        registerAlias("Madgaon", "MAO");
        registerAlias("Borivali", "BVI");
        registerAlias("Vapi", "VAPI");
        registerAlias("Dadar", "DR");
        registerAlias("Thane", "TNA");
        registerAlias("Kalyan", "KYN");
        registerAlias("Lonavala", "LNL");
        registerAlias("Panvel", "PNVL");
        registerAlias("Ratnagiri", "RN");
        registerAlias("Kankavali", "KKW");
        registerAlias("Rourkela", "ROU");
        registerAlias("Tatanagar", "TATA");
        registerAlias("Bargawan", "BRGW");
        registerAlias("Beohari", "BEHR");
        registerAlias("Sihora Road", "SHR");
        registerAlias("Gomoh", "GMO");
        registerAlias("Barkakana", "BRKA");
        registerAlias("Chopan", "CPU");
        registerAlias("Satna", "STA");
        registerAlias("Maihar", "MYR");
        registerAlias("Rewa", "REWA");
        registerAlias("Itarsi", "ET");
        registerAlias("Bina", "BINA");
        registerAlias("Indore", "INDB");
        registerAlias("Shahdol", "SDL");
        registerAlias("Umaria", "UMR");
        registerAlias("Gaya", "GAYA");
        registerAlias("Patna", "PNBE");
        registerAlias("Renukoot", "RNQ");
    }

    private static void registerAlias(String canonicalName, String primaryCode, String... extraCodes) {
        String norm = normalizeBaseName(canonicalName);
        CANONICAL_TO_CODE.put(norm, primaryCode.toUpperCase(Locale.ROOT));
        CODE_TO_CANONICAL.put(primaryCode.toLowerCase(Locale.ROOT), canonicalName);
        for (String extra : extraCodes) {
            CODE_TO_CANONICAL.put(extra.toLowerCase(Locale.ROOT), canonicalName);
        }
    }

    public record RouteMatch(int fromIndex, int toIndex, List<String> stops) {
        public String matchedBoarding() {
            return fromIndex >= 0 && fromIndex < stops.size() ? stops.get(fromIndex) : null;
        }

        public String matchedDestination() {
            return toIndex >= 0 && toIndex < stops.size() ? stops.get(toIndex) : null;
        }
    }

    public List<String> extractOrderedStops(Train train) {
        List<String> stops = new ArrayList<>();
        if (train == null) {
            return stops;
        }
        addIfPresent(stops, train.getSource());
        if (train.getIntermediateStations() != null && !train.getIntermediateStations().isBlank()) {
            for (String raw : train.getIntermediateStations().split(",")) {
                addIfPresent(stops, raw);
            }
        }
        addIfPresent(stops, train.getDestination());
        return stops;
    }

    private void addIfPresent(List<String> list, String raw) {
        if (raw == null || raw.isBlank()) {
            return;
        }
        String trimmed = raw.trim();
        for (String existing : list) {
            if (existing.equalsIgnoreCase(trimmed)) {
                return;
            }
        }
        list.add(trimmed);
    }

    public RouteMatch matchRoute(Train train, String querySource, String queryDestination) {
        List<String> stops = extractOrderedStops(train);
        if (stops.size() < 2) {
            return null;
        }

        String qSrc = querySource != null ? querySource.trim() : "";
        String qDst = queryDestination != null ? queryDestination.trim() : "";

        if (qSrc.isEmpty() && qDst.isEmpty()) {
            return new RouteMatch(0, stops.size() - 1, stops);
        }

        if (!qSrc.isEmpty() && !qDst.isEmpty()) {
            List<Integer> srcMatches = findMatchingIndices(stops, qSrc);
            List<Integer> dstMatches = findMatchingIndices(stops, qDst);

            for (int si : srcMatches) {
                for (int di : dstMatches) {
                    if (si < di) {
                        return new RouteMatch(si, di, stops);
                    }
                }
            }
            return null;
        }

        if (!qSrc.isEmpty()) {
            List<Integer> srcMatches = findMatchingIndices(stops, qSrc);
            for (int si : srcMatches) {
                if (si < stops.size() - 1) {
                    return new RouteMatch(si, stops.size() - 1, stops);
                }
            }
            return null;
        }

        List<Integer> dstMatches = findMatchingIndices(stops, qDst);
        for (int di : dstMatches) {
            if (di > 0) {
                return new RouteMatch(0, di, stops);
            }
        }
        return null;
    }

    public boolean stationMatches(String stationLabel, String query) {
        if (stationLabel == null || query == null || query.isBlank()) {
            return false;
        }
        String rawQuery = query.trim();
        String lowerQuery = rawQuery.toLowerCase(Locale.ROOT);
        String lowerStation = stationLabel.trim().toLowerCase(Locale.ROOT);

        if (lowerStation.equals(lowerQuery)) {
            return true;
        }

        String stationCode = extractCode(stationLabel);
        String stationBase = normalizeBaseName(stationLabel);

        String queryCode = extractCode(rawQuery);
        String queryBase = normalizeBaseName(rawQuery);

        // Expand alias if user typed a station code like "jbp" or "kte" or "sgrl" or "dhn"
        String aliasCanonical = CODE_TO_CANONICAL.get(lowerQuery);
        if (aliasCanonical != null) {
            String aliasNorm = normalizeBaseName(aliasCanonical);
            if (stationBase.equals(aliasNorm) || stationBase.startsWith(aliasNorm + " ")
                    || lowerQuery.equalsIgnoreCase(stationCode)) {
                return true;
            }
        }

        // Exact code match (e.g., station "Katni (KTE)" and query "KTE")
        if (stationCode != null && (stationCode.equalsIgnoreCase(rawQuery)
                || (queryCode != null && stationCode.equalsIgnoreCase(queryCode)))) {
            return true;
        }

        if (stationBase.equals(queryBase)) {
            return true;
        }

        // Word-boundary or prefix match so "katni" matches "Katni", "Katni South", "Katni Jn"
        // and "mumbai" matches "Mumbai Central (MMCT)", "Mumbai CSMT"
        if (queryBase.length() >= 3) {
            if (stationBase.startsWith(queryBase) || lowerStation.contains(queryBase)) {
                return true;
            }
            String knownCode = CANONICAL_TO_CODE.get(stationBase);
            if (knownCode != null && knownCode.equalsIgnoreCase(rawQuery)) {
                return true;
            }
        }

        return false;
    }

    public List<StationSuggestionDTO> buildStationSuggestions(List<Train> trains, String query, String fromStation) {
        Map<String, StationEntry> catalog = new LinkedHashMap<>();

        for (Train train : trains) {
            List<String> stops = extractOrderedStops(train);
            for (int i = 0; i < stops.size(); i++) {
                String stop = stops.get(i);
                String canonical = canonicalDisplayName(stop);
                String code = resolveStationCode(stop);
                String key = normalizeBaseName(canonical) + "|" + (code != null ? code : "");

                StationEntry entry = catalog.computeIfAbsent(key, k -> new StationEntry(canonical, code));
                entry.trains.add("#" + train.getTrainNumber() + " " + train.getTrainName()
                        + " (" + shortName(train.getSource()) + " \u2192 " + shortName(train.getDestination()) + ")");

                for (int j = i + 1; j < stops.size(); j++) {
                    entry.downstream.add(formatWithCode(stops.get(j)));
                }
            }
        }

        String q = query != null ? query.trim().toLowerCase(Locale.ROOT) : "";
        String from = fromStation != null ? fromStation.trim() : "";

        // Determine stations directly reachable downstream from `fromStation`
        Set<String> reachableFromSource = new LinkedHashSet<>();
        if (!from.isEmpty()) {
            for (Train train : trains) {
                List<String> stops = extractOrderedStops(train);
                List<Integer> fromIndices = findMatchingIndices(stops, from);
                if (!fromIndices.isEmpty()) {
                    int firstIdx = fromIndices.get(0);
                    for (int j = firstIdx + 1; j < stops.size(); j++) {
                        reachableFromSource.add(normalizeBaseName(stops.get(j)));
                    }
                }
            }
        }

        List<StationSuggestionDTO> results = new ArrayList<>();
        for (StationEntry entry : catalog.values()) {
            if (!q.isEmpty()) {
                boolean matchesQuery = entry.name.toLowerCase(Locale.ROOT).contains(q)
                        || (entry.code != null && entry.code.toLowerCase(Locale.ROOT).contains(q))
                        || stationMatches(entry.displayName, q);
                if (!matchesQuery) {
                    continue;
                }
            }
            if (!from.isEmpty() && stationMatches(entry.displayName, from)) {
                continue;
            }
            StationSuggestionDTO dto = new StationSuggestionDTO();
            dto.setStationName(entry.name);
            dto.setStationCode(entry.code != null ? entry.code : "");
            dto.setDisplayName(entry.displayName);
            dto.setTrainCount(entry.trains.size());
            dto.setSampleTrains(entry.trains.stream().limit(3).toList());
            dto.setConnectedStations(entry.downstream.stream().limit(5).toList());
            results.add(dto);
        }

        results.sort((a, b) -> {
            if (!from.isEmpty()) {
                boolean aReach = reachableFromSource.contains(normalizeBaseName(a.getStationName()));
                boolean bReach = reachableFromSource.contains(normalizeBaseName(b.getStationName()));
                if (aReach != bReach) {
                    return aReach ? -1 : 1;
                }
            }
            if (!q.isEmpty()) {
                boolean aCode = q.equalsIgnoreCase(a.getStationCode());
                boolean bCode = q.equalsIgnoreCase(b.getStationCode());
                if (aCode != bCode) return aCode ? -1 : 1;
                boolean aPrefix = a.getStationName().toLowerCase(Locale.ROOT).startsWith(q);
                boolean bPrefix = b.getStationName().toLowerCase(Locale.ROOT).startsWith(q);
                if (aPrefix != bPrefix) return aPrefix ? -1 : 1;
            }
            int cmp = Integer.compare(b.getTrainCount(), a.getTrainCount());
            return cmp != 0 ? cmp : a.getStationName().compareToIgnoreCase(b.getStationName());
        });

        return results;
    }

    public String formatWithCode(String rawStation) {
        if (rawStation == null || rawStation.isBlank()) {
            return "";
        }
        String trimmed = rawStation.trim();
        if (CODE_IN_PARENS.matcher(trimmed).find()) {
            return trimmed;
        }
        String code = resolveStationCode(trimmed);
        return code != null ? trimmed + " (" + code + ")" : trimmed;
    }

    public String canonicalDisplayName(String rawStation) {
        if (rawStation == null) return "";
        return CODE_IN_PARENS.matcher(rawStation).replaceAll("").trim().replaceAll("\\s+", " ");
    }

    public String resolveStationCode(String rawStation) {
        String code = extractCode(rawStation);
        if (code != null) {
            return code;
        }
        String norm = normalizeBaseName(rawStation);
        return CANONICAL_TO_CODE.get(norm);
    }

    public String resolveStationNameByCode(String code) {
        if (code == null || code.isBlank()) {
            return "";
        }
        String canonical = CODE_TO_CANONICAL.get(code.trim().toLowerCase(Locale.ROOT));
        return canonical != null ? canonical : code.trim().toUpperCase(Locale.ROOT);
    }

    private String shortName(String rawStation) {
        String code = resolveStationCode(rawStation);
        return code != null ? code : canonicalDisplayName(rawStation);
    }

    private List<Integer> findMatchingIndices(List<String> stops, String query) {
        List<Integer> exact = new ArrayList<>();
        List<Integer> fuzzy = new ArrayList<>();
        for (int i = 0; i < stops.size(); i++) {
            String stop = stops.get(i);
            if (isExactOrCodeMatch(stop, query)) {
                exact.add(i);
            } else if (stationMatches(stop, query)) {
                fuzzy.add(i);
            }
        }
        return !exact.isEmpty() ? exact : fuzzy;
    }

    private boolean isExactOrCodeMatch(String stop, String query) {
        String q = query.trim();
        String qNorm = normalizeBaseName(q);
        String stopNorm = normalizeBaseName(stop);
        if (stop.equalsIgnoreCase(q) || stopNorm.equals(qNorm)) {
            return true;
        }
        String code = resolveStationCode(stop);
        if (code != null && code.equalsIgnoreCase(q)) {
            return true;
        }
        String alias = CODE_TO_CANONICAL.get(q.toLowerCase(Locale.ROOT));
        return alias != null && normalizeBaseName(alias).equals(stopNorm);
    }

    private String extractCode(String raw) {
        if (raw == null) return null;
        Matcher m = CODE_IN_PARENS.matcher(raw);
        return m.find() ? m.group(1).toUpperCase(Locale.ROOT) : null;
    }

    public static String normalizeBaseName(String raw) {
        if (raw == null) return "";
        String noParens = CODE_IN_PARENS.matcher(raw).replaceAll(" ");
        return noParens.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private static class StationEntry {
        final String name;
        final String code;
        final String displayName;
        final Set<String> trains = new LinkedHashSet<>();
        final Set<String> downstream = new LinkedHashSet<>();

        StationEntry(String name, String code) {
            this.name = name;
            this.code = code;
            this.displayName = code != null && !code.isBlank() ? name + " (" + code + ")" : name;
        }
    }
}
