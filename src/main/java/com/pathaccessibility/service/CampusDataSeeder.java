package com.pathaccessibility.service;

import com.pathaccessibility.entity.AppUser;
import com.pathaccessibility.entity.CampusNode;
import com.pathaccessibility.entity.PathSegment;
import com.pathaccessibility.entity.PathwayReport;
import com.pathaccessibility.enums.*;
import com.pathaccessibility.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Seeds default demo accounts and the road-aligned College Campus Master Plan graph
 * matching /images/college-campus-map.jpg (1248 x 832, 1 px = 0.5 m).
 * Every road segment traces the exact grey paved walkways/roads using waypoints.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CampusDataSeeder implements CommandLineRunner {

    private static final int IMG_HEIGHT = 832;

    private final AppUserRepository userRepository;
    private final CampusNodeRepository nodeRepository;
    private final PathSegmentRepository segmentRepository;
    private final PathwayReportRepository reportRepository;
    private final VisionObservationRepository observationRepository;
    private final RouteEvaluationLogRepository evaluationLogRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(String... args) {
        seedUsers();
        seedCampusGraph();
    }

    private void seedUsers() {
        if (!userRepository.existsByUsername("student")) {
            userRepository.save(AppUser.builder()
                    .username("student")
                    .fullName("Aarav Sharma (Student)")
                    .email("student@college.edu")
                    .passwordHash(passwordEncoder.encode("student123"))
                    .role(UserRole.USER)
                    .defaultProfile(MobilityProfileType.WHEELCHAIR)
                    .avoidStairs(true)
                    .preferRamps(true)
                    .avoidUnevenSurface(true)
                    .avoidUnknownSegments(true)
                    .build());
        }

        if (!userRepository.existsByUsername("admin")) {
            userRepository.save(AppUser.builder()
                    .username("admin")
                    .fullName("Campus Accessibility Reviewer")
                    .email("reviewer@college.edu")
                    .passwordHash(passwordEncoder.encode("admin123"))
                    .role(UserRole.ADMIN)
                    .defaultProfile(MobilityProfileType.GENERAL_PEDESTRIAN)
                    .avoidStairs(false)
                    .preferRamps(false)
                    .avoidUnevenSurface(false)
                    .avoidUnknownSegments(false)
                    .build());
        }
    }

    private void seedCampusGraph() {
        // Upgrade older seed versions or refresh when missing newly mapped buildings
        boolean hasOldFlatRoadRamps = segmentRepository.findAll().stream()
                .anyMatch(s -> "South Spine Road (11-19)".equals(s.getName()) && Boolean.TRUE.equals(s.getHasRamp()));
        boolean missingNewPlaces = nodeRepository.findByCode("SILVER_JUBILEE_1").isEmpty()
                || nodeRepository.findByCode("BOYS_HOSTEL_26").isEmpty();
        boolean needsRoadGraphUpgrade = nodeRepository.count() > 0
                && (nodeRepository.findByCode("J_SPINE_M1").isEmpty()
                || hasOldFlatRoadRamps
                || missingNewPlaces
                || segmentRepository.findAll().stream().anyMatch(s -> s.getWaypointsJson() == null));

        if (needsRoadGraphUpgrade) {
            log.info("Upgrading campus graph to road-aligned waypoints matching college-campus-map.jpg...");
            evaluationLogRepository.deleteAll();
            reportRepository.deleteAll();
            observationRepository.deleteAll();
            segmentRepository.deleteAll();
            nodeRepository.deleteAll();
        }

        if (nodeRepository.count() > 0) {
            return;
        }

        String campus = "College Campus Master Plan";

        // ---- 1. Road Intersection Junctions (placed directly on grey campus roads) ----
        CampusNode jGateEntry   = junc("J_GATE_ENTRY",   "Main Gate Road Entry",       716, 725, campus);
        CampusNode jSpineS1     = junc("J_SPINE_S1",     "South Spine Road",           704, 650, campus);
        CampusNode jSpineS2     = junc("J_SPINE_S2",     "South-Mid Spine Junction",   704, 575, campus);
        CampusNode jSpineM1     = junc("J_SPINE_M1",     "Central Spine Junction",     704, 480, campus);
        CampusNode jSpineM2     = junc("J_SPINE_M2",     "ECE Spine Junction",         704, 392, campus);
        CampusNode jSpineN1     = junc("J_SPINE_N1",     "North-Mid Spine Junction",   704, 315, campus);
        CampusNode jSpineN2     = junc("J_SPINE_N2",     "Auditorium North Junction",  724, 260, campus);
        CampusNode jSpineN3     = junc("J_SPINE_N3",     "Classrooms Wing Junction",   724, 205, campus);

        CampusNode jEast18S     = junc("J_EAST_18_S",    "Girls Hostel Road Junction", 878, 575, campus);
        CampusNode jEast13S     = junc("J_EAST_13_S",    "SOM South Junction",         878, 480, campus);
        CampusNode jEast13N     = junc("J_EAST_13_N",    "SOM North Junction",         878, 392, campus);
        CampusNode jEast15N     = junc("J_EAST_15_N",    "First Year Road Junction",   878, 315, campus);
        CampusNode jEast14N     = junc("J_EAST_14_N",    "North-East Avenue Junction", 878, 254, campus);
        CampusNode jFarE392     = junc("J_FAR_E_392",    "East Wing Road",             1005, 392, campus);
        CampusNode jFarE315     = junc("J_FAR_E_315",    "Dean Quarters Junction",     1005, 315, campus);
        CampusNode jFarE254     = junc("J_FAR_E_254",    "East Hostel Road",           1005, 254, campus);
        CampusNode jNe24        = junc("J_NE_24",        "North Hostel Junction",      905, 148, campus);

        CampusNode jNorthMid    = junc("J_NORTH_MID",    "Portal East Junction",       765, 198, campus);
        CampusNode jNorthTop    = junc("J_NORTH_TOP",    "North Perimeter Road",       778, 86,  campus);
        CampusNode jNwCorner    = junc("J_NW_CORNER",    "North-West Perimeter",       604, 72,  campus);
        CampusNode jW6Mid       = junc("J_W6_MID",       "Portal West Road",           604, 205, campus);
        CampusNode jW5Top       = junc("J_W5_TOP",       "Auditorium West Road",       608, 278, campus);
        CampusNode jW24         = junc("J_W_24",         "West Campus Junction",       608, 532, campus);
        CampusNode jTrackSE     = junc("J_TRACK_SE",     "Track South-East Road",      572, 532, campus);
        CampusNode jTrackNE     = junc("J_TRACK_NE",     "Track North-East Road",      572, 278, campus);
        CampusNode jTrackWMid   = junc("J_TRACK_W_MID",  "West Track Entry",           422, 435, campus);
        CampusNode jTrackNW     = junc("J_TRACK_NW",     "Track North-West Road",      422, 282, campus);

        // ---- 2. Campus Places & Buildings (visible on map and Start/End dropdowns) ----
        CampusNode mainGate        = bldg("MAIN_GATE",        "Main Gate",                         NodeCategory.GATE,       722, 745, campus, true,  "Main campus entry from perimeter road.");
        CampusNode parking         = bldg("PARKING",          "Campus Parking",                    NodeCategory.PARKING,    835, 680, campus, true,  "Main parking lot near Gate and Block 19.");
        CampusNode silverJubilee1  = bldg("SILVER_JUBILEE_1", "1. Silver Jubilee Block",           NodeCategory.ACADEMIC,   642, 425, campus, true,  "Central courtyard building between Monument Plaza and Mech Block 11.");
        CampusNode monumentPlaza   = bldg("MONUMENT_PLAZA",   "Central Monument Plaza",            NodeCategory.ADMIN,      648, 368, campus, true,  "Landscaped monument plaza south of Auditorium (5).");
        CampusNode civil19         = bldg("CIVIL_19",         "19. Civil Engineering Block",       NodeCategory.ACADEMIC,   782, 615, campus, true,  "Proposed Civil Engineering Block with courtyard.");
        CampusNode girlsHostel20   = bldg("GIRLS_HOSTEL_20",  "20. Girls Hostel",                  NodeCategory.HOSTEL,     895, 598, campus, true,  "Girls Hostel North wing on south-east campus.");
        CampusNode girlsHostel20S  = bldg("GIRLS_HOSTEL_20S", "20S. Girls Hostel South Wing",      NodeCategory.HOSTEL,     875, 646, campus, true,  "Girls Hostel South wing above parking.");
        CampusNode centralLawn     = bldg("CENTRAL_LAWN",     "Central Lawn & OAT",                NodeCategory.SPORTS,     892, 520, campus, true,  "Open green lawn between SOM (16) and Girls Hostel (20).");
        CampusNode mech11          = bldg("MECH_11",          "11. Mech Engineering Block",        NodeCategory.ACADEMIC,   650, 535, campus, true,  "Mechanical Engineering labs and classrooms.");
        CampusNode staff21         = bldg("STAFF_21",         "21. Staff Accommodation",           NodeCategory.HOSTEL,     592, 575, campus, true,  "Staff quarters adjacent to Amenities Centre.");
        CampusNode amenities22     = bldg("AMENITIES_22",     "22. Student Amenities Centre",      NodeCategory.CANTEEN,    532, 565, campus, true,  "Canteen, student lounge, and amenities.");
        CampusNode medical23       = bldg("MEDICAL_23",       "23. Medical Block",                 NodeCategory.MEDICAL,    560, 588, campus, true,  "Campus medical & courtyard wing next to Amenities Centre.");
        CampusNode classroom18     = bldg("CLASSROOM_18",     "18. Classroom Block",               NodeCategory.ACADEMIC,   782, 515, campus, true,  "Central U-shaped classroom block.");
        CampusNode ece13           = bldg("ECE_13",           "13. ECE Block",                     NodeCategory.ACADEMIC,   785, 425, campus, true,  "Electronics & Communication Engineering block.");
        CampusNode som16           = bldg("SOM_16",           "16. SOM School of Management",      NodeCategory.ADMIN,      895, 425, campus, true,  "School of Management with amphitheater.");
        CampusNode workshop10      = bldg("WORKSHOP_10",      "10. Workshop Block",                NodeCategory.ACADEMIC,   782, 345, campus, true,  "Engineering workshops.");
        CampusNode firstYear15     = bldg("FIRST_YEAR_15",    "15. First Year Block",              NodeCategory.ACADEMIC,   878, 345, campus, true,  "First-year classrooms and labs.");
        CampusNode eastBlock16     = bldg("EAST_BLOCK_16",    "16E. East Classroom Wing",          NodeCategory.ACADEMIC,   955, 345, campus, null,  "East classroom block.");
        CampusNode eng14           = bldg("ENG_14",           "14. Engineering Block",             NodeCategory.ACADEMIC,   815, 285, campus, true,  "Central engineering wing along north avenue.");
        CampusNode newExt12        = bldg("NEW_EXT_12",       "12. New Block Extension",           NodeCategory.ACADEMIC,   938, 290, campus, true,  "New academic extension.");
        CampusNode dean31          = bldg("DEAN_31",          "31. Dean / Staff Quarters",         NodeCategory.ADMIN,     1028, 330, campus, null,  "East residential & dean quarters.");
        CampusNode auditorium5     = bldg("AUDITORIUM_5",     "5. Auditorium",                     NodeCategory.AUDITORIUM, 650, 280, campus, true,  "Main campus auditorium.");
        CampusNode classrooms3     = bldg("CLASSROOMS_3",     "3. Central Classrooms Wing",        NodeCategory.ACADEMIC,   675, 200, campus, true,  "Classrooms wing connecting to Portal Block.");
        CampusNode portal6         = bldg("PORTAL_6",         "6. Portal / Admin Block",           NodeCategory.ADMIN,      675, 130, campus, true,  "Main Portal & Administrative complex.");
        CampusNode north16         = bldg("NORTH_16",         "16N. North Academic Block",         NodeCategory.ACADEMIC,   788, 210, campus, true,  "North academic building.");
        CampusNode northWorkshop10 = bldg("NORTH_WORKSHOP_10","10N. North Workshop Wing",          NodeCategory.ACADEMIC,   845, 128, campus, null,  "North workshop wing.");
        CampusNode northRes19      = bldg("NORTH_RES_19",     "19N. North Research Wing",          NodeCategory.ACADEMIC,   945, 132, campus, null,  "North research wing.");
        CampusNode hostelA24N      = bldg("HOSTEL_A_24N",     "24. Hostel A Block",                NodeCategory.HOSTEL,     935, 205, campus, true,  "Hostel A Block (North).");
        CampusNode eastWing16      = bldg("EAST_WING_16",     "16NE. North-East Wing",             NodeCategory.ACADEMIC,  1018, 178, campus, null,  "North-east academic wing.");
        CampusNode hostelA24S      = bldg("HOSTEL_A_24S",     "24S. Hostel A South Annex",         NodeCategory.HOSTEL,     582, 465, campus, true,  "Hostel A South wing.");
        CampusNode hostelB25       = bldg("HOSTEL_B_25",      "25. Hostel B Block",                NodeCategory.HOSTEL,     582, 380, campus, true,  "Hostel B Block beside track.");
        CampusNode medical15       = bldg("MEDICAL_15",       "15W. West Academic Wing",           NodeCategory.ACADEMIC,   580, 295, campus, true,  "West academic & support wing.");
        CampusNode sportsGround    = bldg("SPORTS_GROUND",    "Athletic Track & Sports Ground",    NodeCategory.SPORTS,     488, 390, campus, true,  "400m athletic track and field.");
        CampusNode boysHostel26    = bldg("BOYS_HOSTEL_26",   "26. Boys Hostel 1",                 NodeCategory.HOSTEL,     362, 345, campus, null,  "Boys Hostel 1 west of Boys Hostel 2.");
        CampusNode boysHostel37    = bldg("BOYS_HOSTEL_37",   "37. Boys Hostel 2",                 NodeCategory.HOSTEL,     405, 345, campus, null,  "Boys Hostel 2 west of track.");
        CampusNode hostel40        = bldg("HOSTEL_40",        "40. West Hostel Wing",              NodeCategory.HOSTEL,     395, 276, campus, null,  "North-west hostel block.");
        CampusNode staffHousing28  = bldg("STAFF_HOUSING_28", "28. Proposed Staff Housing",        NodeCategory.HOSTEL,     325, 390, campus, true,  "Staff housing north of Guest House.");
        CampusNode guestHouse30    = bldg("GUEST_HOUSE_30",   "30. Guest House",                   NodeCategory.ADMIN,      325, 435, campus, true,  "Campus Guest House.");
        CampusNode boysHostel29    = bldg("BOYS_HOSTEL_29",   "29. Boys Hostel 3",                 NodeCategory.HOSTEL,     248, 435, campus, true,  "Boys Hostel 3 at west end.");

        // ---- 3. Road Network Spine Segments (flat level roads: hasStairs=false, hasRamp=false; curb-cut crossings: hasRamp=true) ----
        road("Main Gate Entrance Road", mainGate, jGateEntry, pts(722,745, 716,725), false, true, true, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.96, "Main entry road with curb ramp.");
        road("South Gate to Spine Avenue", jGateEntry, jSpineS1, pts(716,725, 708,690, 704,650), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.96, "Level main campus boulevard.");
        road("South Spine Road (11-19)", jSpineS1, jSpineS2, pts(704,650, 704,575), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.96, "Flat shaded central spine avenue.");
        road("Central Spine Road (11-18)", jSpineS2, jSpineM1, pts(704,575, 704,480), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.96, "Wide level central walkway.");
        road("Mid Spine Road (13)", jSpineM1, jSpineM2, pts(704,480, 704,392), false, true, true, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.93, "Central avenue with crosswalk and curb ramp.");
        road("North-Mid Spine Road (10)", jSpineM2, jSpineN1, pts(704,392, 704,315), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.94, "Level paved road.");
        road("Spine Curve Past Auditorium", jSpineN1, jSpineN2, pts(704,315, 712,285, 724,260), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.91, "Curved avenue beside Auditorium.");
        road("North Spine to Wing 3", jSpineN2, jSpineN3, pts(724,260, 724,205), false, false, false, false, false, false, false, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.89, "Level road east of Auditorium.");

        // South & East Parking Loop
        road("South Parking Drive", jGateEntry, parking, pts(716,725, 765,712, 835,680), false, true, true, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.94, "Paved parking driveway with crosswalk and curb ramp.");
        road("East Parking Road to Girls Hostel", parking, jEast18S, pts(835,680, 955,658, 982,625, 965,575, 878,575), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.91, "Flat east parking perimeter road.");

        // Horizontal East-West Roads across Academic Grid
        road("South Academic Road (18-19)", jSpineS2, jEast18S, pts(704,575, 878,575), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.93, "Level paved road between Blocks 18 & 19.");
        road("Central Academic Road (13-18)", jSpineM1, jEast13S, pts(704,480, 878,480), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.92, "Level paved road between Blocks 13 & 18.");
        road("Workshop-ECE Road (10-13)", jSpineM2, jEast13N, pts(704,392, 878,392), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.91, "Level paved road between Blocks 10 & 13.");
        road("North Academic Road (14-10)", jSpineN1, jEast15N, pts(704,315, 745,315, 878,315), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.91, "Level avenue below Block 14.");
        road("Upper Avenue Above Block 14", jSpineN2, jEast14N, pts(724,260, 765,254, 878,254), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.90, "Flat tree-lined avenue north of Block 14.");

        // East Vertical Avenue (x=878)
        road("East Avenue (18-20 to 16 SOM)", jEast18S, jEast13S, pts(878,575, 878,480), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.91, "Level campus road.");
        road("East Avenue Along SOM (16)", jEast13S, jEast13N, pts(878,480, 878,392), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.92, "Level avenue beside SOM.");
        road("East Avenue Along First Year (15)", jEast13N, jEast15N, pts(878,392, 878,315), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.91, "Level road past Block 15.");
        road("East Avenue Across Block 14-12", jEast15N, jEast14N, pts(878,315, 878,254), false, false, false, false, false, false, false, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.89, "Flat connector between 14 and 12.");

        // Far-East Roads (16E, 12, 24, 31)
        road("East Wing Road (16E)", jEast13N, jFarE392, pts(878,392, 1005,392), false, false, false, false, false, false, false, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.86, "Level road below Block 16E.");
        road("New Ext Road (12)", jEast15N, jFarE315, pts(878,315, 1005,315), false, false, false, false, false, false, false, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.88, "Flat road south of Block 12.");
        road("Hostel A South Road", jEast14N, jFarE254, pts(878,254, 1005,254), false, false, false, false, false, false, false, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.87, "Flat road south of Hostel A.");
        road("Far-East Perimeter (392-315)", jFarE392, jFarE315, pts(1005,392, 1005,315), null, null, false, null, false, false, false, SurfaceQuality.UNKNOWN, VerificationStatus.UNKNOWN, 0.0, "Unverified east walkway (UNKNOWN).");
        road("Far-East Road (315-254)", jFarE315, jFarE254, pts(1005,315, 1005,254), false, false, true, true, false, false, false, SurfaceQuality.POTHOLED, VerificationStatus.VERIFIED, 0.86, "Potholes and utility pipes near Dean Quarters.");
        road("North-East Loop Around Hostel A", jEast14N, jNe24, pts(878,254, 905,235, 905,148), false, false, false, false, false, false, false, SurfaceQuality.MODERATE, VerificationStatus.PARTIAL, 0.70, "Garden road west of Hostel A.");
        road("East Perimeter North Loop", jFarE254, jNe24, pts(1005,254, 1005,185, 995,145, 905,148), false, false, false, false, false, false, false, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.85, "North-east perimeter road.");

        // North Campus Loop (Portal 6, Auditorium 5, Classrooms 3)
        road("Portal South Corridor (3)", jSpineN3, jW6Mid, pts(724,205, 604,205), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.91, "Level covered walkway below Portal Block.");
        road("Portal East Road", jSpineN3, jNorthMid, pts(724,205, 765,198), false, false, false, false, false, true, false, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.88, "Paved plaza road.");
        road("Portal-16N Outer Road", jNorthMid, jNorthTop, pts(765,198, 765,140, 778,86), false, false, false, false, false, false, false, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.87, "North avenue between Blocks 6 and 10N.");
        road("North Perimeter Road Above Portal", jNorthTop, jNwCorner, pts(778,86, 675,72, 604,72), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.90, "Wide perimeter road north of Portal Block.");
        road("West Perimeter Along Portal (6)", jNwCorner, jW6Mid, pts(604,72, 604,205), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.91, "West campus perimeter road.");
        road("West Perimeter Along Auditorium (5)", jW6Mid, jW5Top, pts(604,205, 608,278), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.91, "Road west of Auditorium.");

        // West Campus Road & Sports Track Loop
        road("West Road Along Hostels (25-24)", jW5Top, jW24, pts(608,278, 608,410, 608,532), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.92, "Level north-south road between Hostels and Mech Block.");
        road("South Road Around Mech (11) to Gate", jW24, jSpineS1, pts(608,532, 608,615, 645,655, 704,650), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.91, "Level road wrapping south of Mech Block 11.");
        road("West Cross Road to Track SE", jW24, jTrackSE, pts(608,532, 572,532), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.94, "Level junction road.");
        road("Track East Road (25-24)", jTrackSE, jTrackNE, pts(572,532, 572,278), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.92, "Level walkway east of athletic track.");
        road("Track North Road", jTrackNE, jTrackNW, pts(572,278, 422,282), false, false, false, false, false, true, false, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.89, "Paved road north of sports ground.");
        road("Track West Road (North)", jTrackNW, jTrackWMid, pts(422,282, 422,435), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.91, "Level road west of athletic track.");
        road("Track South Curved Road", jTrackWMid, jTrackSE, pts(422,435, 422,505, 445,528, 488,536, 572,532), false, true, true, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.92, "Curved perimeter road south of track with curb ramp.");
        road("Track North-East Link to Auditorium", jTrackNE, jW5Top, pts(572,278, 608,278), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.90, "Level connector past Block 15W.");

        // ---- 4. Building Entrance Connectors (hasRamp=true only where an actual access ramp exists) ----
        road("Civil Block (19) West Entrance", jSpineS1, civil19, pts(704,650, 704,615, 782,615), false, true, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.92, "Accessible ramp entrance to Block 19.");
        road("Civil Block (19) North Entrance", civil19, jSpineS2, pts(782,615, 760,575, 704,575), false, false, false, false, false, true, false, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.90, "Level north walkway from Block 19.");
        road("Girls Hostel (20) Entrance", jEast18S, girlsHostel20, pts(878,575, 878,608, 895,608), false, true, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.91, "Ramp entry to Girls Hostel.");
        road("Mech Block (11) East Entrance", jSpineS2, mech11, pts(704,575, 704,535, 650,535), false, true, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.93, "Ramp entrance on central spine.");
        road("Mech Block (11) West Entrance", jW24, mech11, pts(608,532, 650,535), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.91, "Level west entry to Mech Block.");
        road("Staff Accommodation (21) Entrance", jW24, staff21, pts(608,532, 608,575, 592,575), false, false, false, false, false, true, false, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.89, "Flat path to Staff Accommodation.");
        road("Student Amenities (22) Entrance", jTrackSE, amenities22, pts(572,532, 532,532, 532,565), false, true, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.94, "Accessible ramp entrance to Student Amenities.");
        road("Classroom Block (18) West Entry", jSpineM1, classroom18, pts(704,480, 704,515, 782,515), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.92, "Level step-free entry to Classroom Block 18.");
        road("Classroom Block (18) East Entry", classroom18, jEast13S, pts(782,515, 878,515, 878,480), false, false, false, false, false, true, false, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.90, "Level east walkway of Block 18.");
        road("ECE Block (13) West Entry", jSpineM2, ece13, pts(704,392, 704,425, 785,425), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.91, "Level entry to ECE Block.");
        road("ECE Block (13) South Entry", ece13, jEast13S, pts(785,425, 785,480, 878,480), false, false, false, false, false, true, false, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.90, "Flat south road from ECE Block.");
        road("SOM (16) West Ramp Entry", jEast13N, som16, pts(878,392, 878,425, 895,425), false, true, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.92, "Accessible entrance ramp to SOM.");
        road("SOM (16) South Ramp Entry", som16, jEast13S, pts(895,425, 878,425, 878,480), false, true, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.91, "South ramp approach to SOM.");
        road("Workshop (10) North Entry", jSpineN1, workshop10, pts(704,315, 782,315, 782,345), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.91, "Level workshop north entrance.");
        road("Workshop (10) South Entry", workshop10, jEast13N, pts(782,345, 782,392, 878,392), false, false, false, false, false, false, false, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.89, "Flat workshop south path.");
        road("First Year (15) Road Frontage", jEast15N, firstYear15, pts(878,315, 878,345), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.92, "Level entry off East Avenue.");
        road("First Year (15) South Path", firstYear15, jEast13N, pts(878,345, 878,392), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.92, "Flat path toward SOM.");
        road("East Classroom (16E) Path", jEast13N, eastBlock16, pts(878,392, 955,392, 955,345), false, false, false, false, false, false, false, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.85, "Level south entry to Block 16E.");
        road("Engineering Block (14) Entry", jSpineN1, eng14, pts(704,315, 815,315, 815,285), false, true, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.90, "South ramp into Block 14.");
        road("Engineering Block (14) North Exit", eng14, jEast14N, pts(815,285, 815,254, 878,254), false, false, false, false, false, false, false, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.88, "Flat north avenue exit from Block 14.");
        road("New Extension (12) Entry", jEast15N, newExt12, pts(878,315, 938,315, 938,290), false, false, false, false, false, false, false, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.88, "Level entry to Block 12.");
        road("Dean Quarters (31) Entry", jFarE315, dean31, pts(1005,315, 1028,330), false, false, false, false, false, false, false, SurfaceQuality.MODERATE, VerificationStatus.PARTIAL, 0.68, "Gate into Dean Quarters.");
        road("Auditorium (5) East Plaza Ramp", jSpineN2, auditorium5, pts(724,260, 704,280, 650,280), false, true, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.92, "Accessible ramp into Auditorium.");
        road("Auditorium (5) West Entry", jW5Top, auditorium5, pts(608,278, 650,280), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.90, "Level west access to Auditorium.");
        road("Classrooms (3) Entrance", jSpineN3, classrooms3, pts(724,205, 675,200), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.91, "Level entry to Wing 3.");
        road("Portal Block (6) Courtyard Path", classrooms3, portal6, pts(675,200, 675,130), false, true, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.93, "Main accessible corridor & ramp to Portal Block.");
        road("Portal Block (6) West Drive", jW6Mid, portal6, pts(604,205, 604,130, 675,130), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.90, "Level west driveway into Portal Block.");
        road("North Block (16N) Path", jNorthMid, north16, pts(765,198, 788,210), false, false, false, false, false, false, false, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.88, "Level entry to North Academic Block 16N.");
        road("North Block (16N) to East Ave", north16, jEast14N, pts(788,210, 788,254, 878,254), false, false, false, false, false, false, false, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.87, "Flat path south to avenue.");
        road("North Workshop (10N) Entry", jNorthMid, northWorkshop10, pts(765,198, 765,140, 845,128), null, null, false, null, false, false, false, SurfaceQuality.UNKNOWN, VerificationStatus.UNKNOWN, 0.0, "Unverified northern workshop footpath (UNKNOWN).");
        road("North Research (19N) Entry", jNe24, northRes19, pts(905,148, 945,132), null, null, false, null, false, false, false, SurfaceQuality.UNKNOWN, VerificationStatus.UNKNOWN, 0.0, "Unverified path to Research Wing 19N (UNKNOWN).");
        road("Hostel A (24) West Entry", jEast14N, hostelA24N, pts(878,254, 905,235, 905,205, 935,205), false, false, false, false, false, false, false, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.87, "Level paved entry to Hostel A.");
        road("North-East Wing (16NE) Path", jFarE254, eastWing16, pts(1005,254, 1005,185, 1018,178), null, null, false, null, false, false, false, SurfaceQuality.UNKNOWN, VerificationStatus.UNKNOWN, 0.0, "Unverified east wing walkway (UNKNOWN).");

        // West Track & Hostel Entrances
        road("Hostel A South (24S) Entry", jTrackSE, hostelA24S, pts(572,532, 572,465, 582,465), false, false, false, false, false, true, false, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.89, "Flat path to Hostel A South.");
        road("Hostel B (25) Entry", jTrackSE, hostelB25, pts(572,532, 572,380, 582,380), false, false, false, false, false, true, false, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.89, "Flat path along track to Hostel B.");
        road("West Medical Wing (15W) Entry", jTrackNE, medical15, pts(572,278, 572,295, 580,295), false, true, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.90, "Accessible ramp entry to Medical Wing.");
        road("Sports Ground South Entrance", jTrackSE, sportsGround, pts(572,532, 488,536, 488,480, 488,390), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.93, "Level entry into Athletic Track.");
        road("Sports Ground West Entrance", jTrackWMid, sportsGround, pts(422,435, 422,390, 488,390), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.91, "Level west entry to track.");
        road("Boys Hostel 2 (37) Road", jTrackNW, boysHostel37, pts(422,282, 422,345, 405,345), null, null, false, null, false, false, false, SurfaceQuality.UNKNOWN, VerificationStatus.UNKNOWN, 0.0, "Unverified entry to Boys Hostel 2 (UNKNOWN).");
        road("West Hostel (40) Road", jTrackNW, hostel40, pts(422,282, 395,276), null, null, false, null, false, false, false, SurfaceQuality.UNKNOWN, VerificationStatus.UNKNOWN, 0.0, "Unverified path to Block 40 (UNKNOWN).");
        road("Guest House (30) Avenue", jTrackWMid, guestHouse30, pts(422,435, 325,435), false, true, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.92, "Access ramp avenue to Guest House.");
        road("Staff Housing (28) Path", jTrackWMid, staffHousing28, pts(422,435, 422,390, 325,390), false, false, false, false, false, false, false, SurfaceQuality.MODERATE, VerificationStatus.PARTIAL, 0.72, "Path north of Guest House.");
        road("Boys Hostel 3 (29) Path", guestHouse30, boysHostel29, pts(325,435, 248,435), false, false, false, false, false, true, false, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.90, "Flat paved walkway to Boys Hostel 3.");
        road("Silver Jubilee Block (1) Spine Entry", jSpineM2, silverJubilee1, pts(704,392, 704,425, 642,425), false, true, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.92, "Accessible ramp entrance to Silver Jubilee Block.");
        road("Central Monument Plaza Walkway", jSpineM2, monumentPlaza, pts(704,392, 704,368, 648,368), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.93, "Level paved plaza around Central Monument.");
        road("Monument Plaza to Auditorium", monumentPlaza, auditorium5, pts(648,368, 648,325, 650,280), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.90, "Plaza promenade north to Auditorium.");
        road("Girls Hostel South Wing (20S) Path", parking, girlsHostel20S, pts(835,680, 875,665, 875,646), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.90, "Walkway from Parking to Girls Hostel South.");
        road("Girls Hostel South to North Link", girlsHostel20S, girlsHostel20, pts(875,646, 878,608, 895,598), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.90, "Level hostel courtyard walkway.");
        road("Central Lawn & OAT East Path", jEast13S, centralLawn, pts(878,480, 878,520, 892,520), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.91, "Level lawn walkway east of Classroom Block 18.");
        road("Central Lawn to Girls Hostel", centralLawn, girlsHostel20, pts(892,520, 878,575, 895,598), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.90, "South lawn path to Girls Hostel.");
        road("Medical Block (23) Courtyard Path", amenities22, medical23, pts(532,565, 560,588), false, false, false, false, false, true, true, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.91, "Level path between Amenities Centre and Medical Block.");
        road("Boys Hostel 1 (26) Road", jTrackNW, boysHostel26, pts(422,282, 362,282, 362,345), null, null, false, null, false, false, false, SurfaceQuality.UNKNOWN, VerificationStatus.UNKNOWN, 0.0, "Unverified path to Boys Hostel 1 (UNKNOWN).");
        road("Boys Hostel 1 to Staff Housing", boysHostel26, staffHousing28, pts(362,345, 362,390, 325,390), false, false, false, false, false, false, false, SurfaceQuality.MODERATE, VerificationStatus.PARTIAL, 0.72, "Walkway connecting Boys Hostel 1 and Staff Housing.");

        // ---- 5. Stepped Shortcuts & Blocked Paths (triggering AI detour comparisons) ----
        road("ECE (13) Amphitheater Steps to SOM (16)", ece13, som16, pts(785,425, 835,440, 862,435, 895,425), true, false, false, false, false, false, false, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.95, "Stepped amphitheater shortcut between ECE and SOM (Avoid for Wheelchair).");
        road("Portal (6) Plaza Steps to North Block (16N)", portal6, north16, pts(675,130, 725,165, 760,195, 788,210), true, false, false, false, false, false, false, SurfaceQuality.SMOOTH, VerificationStatus.VERIFIED, 0.94, "Granite staircase descending to Block 16N.");
        road("Mech (11) Courtyard Steps to Auditorium", mech11, auditorium5, pts(650,535, 650,415, 650,280), true, false, false, false, false, false, false, SurfaceQuality.MODERATE, VerificationStatus.VERIFIED, 0.92, "Stepped courtyard path past Fountain.");
        PathSegment blockedDrainPath = road("Amenities (22) Drain Repair Shortcut", amenities22, jTrackWMid, pts(532,565, 490,542, 445,525, 422,435), false, false, true, true, true, false, false, SurfaceQuality.UNEVEN, VerificationStatus.VERIFIED, 0.90, "Temporarily blocked for stormwater drain maintenance.");

        reportRepository.saveAll(List.of(
                PathwayReport.builder()
                        .segment(blockedDrainPath)
                        .reporterName("Campus Accessibility Committee")
                        .featureType(DetectedFeatureType.BLOCKED_PATH)
                        .severity("HIGH")
                        .description("Drainage work near Amenities (22) — use Track South Curved Road instead.")
                        .status(ReportStatus.VERIFIED)
                        .build(),
                PathwayReport.builder()
                        .segment(segmentRepository.findAll().stream()
                                .filter(s -> s.getName().contains("North Workshop (10N)"))
                                .findFirst().orElse(blockedDrainPath))
                        .reporterName("Civil Dept Volunteer")
                        .featureType(DetectedFeatureType.UNKNOWN)
                        .severity("LOW")
                        .description("Needs camera scan near Workshop 10N.")
                        .status(ReportStatus.PENDING)
                        .build()
        ));

        log.info("Seeded {} road-aligned campus nodes and {} road segments.",
                nodeRepository.count(), segmentRepository.count());
    }

    private CampusNode junc(String code, String name, int px, int py, String campus) {
        return nodeRepository.save(CampusNode.builder()
                .code(code)
                .name(name)
                .category(NodeCategory.JUNCTION)
                .latitude(IMG_HEIGHT - py)
                .longitude(px)
                .campusName(campus)
                .accessibleEntrance(true)
                .description("Campus road intersection")
                .build());
    }

    private CampusNode bldg(String code, String name, NodeCategory cat, int px, int py,
                            String campus, Boolean accessibleEntrance, String desc) {
        return nodeRepository.save(CampusNode.builder()
                .code(code)
                .name(name)
                .category(cat)
                .latitude(IMG_HEIGHT - py)
                .longitude(px)
                .campusName(campus)
                .accessibleEntrance(accessibleEntrance)
                .description(desc)
                .build());
    }

    private PathSegment road(String name, CampusNode start, CampusNode end, List<int[]> pxPoints,
                             Boolean stairs, Boolean ramp, Boolean crossing, Boolean obstacle,
                             Boolean blocked, Boolean slopeVerified, Boolean widthVerified,
                             SurfaceQuality surface, VerificationStatus status, double conf, String notes) {
        double dist = 0.0;
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < pxPoints.size(); i++) {
            int[] p = pxPoints.get(i);
            double lat = IMG_HEIGHT - p[1];
            double lng = p[0];
            if (i > 0) {
                int[] prev = pxPoints.get(i - 1);
                dist += Math.hypot(p[0] - prev[0], p[1] - prev[1]) * 0.5;
                json.append(",");
            }
            json.append(String.format(Locale.US, "[%.1f,%.1f]", lat, lng));
        }
        json.append("]");

        return segmentRepository.save(PathSegment.builder()
                .name(name)
                .startNode(start)
                .endNode(end)
                .bidirectional(true)
                .distanceMeters(Math.max(6.0, Math.round(dist * 10.0) / 10.0))
                .hasStairs(stairs)
                .hasRamp(ramp)
                .hasCrossing(crossing)
                .hasObstacle(obstacle)
                .isBlocked(blocked)
                .slopeVerified(slopeVerified)
                .widthVerified(widthVerified)
                .surfaceQuality(surface)
                .verificationStatus(status)
                .confidenceScore(conf)
                .lastObservedAt(status == VerificationStatus.UNKNOWN ? null : Instant.now())
                .waypointsJson(json.toString())
                .notes(notes)
                .build());
    }

    private static List<int[]> pts(int... coords) {
        List<int[]> list = new ArrayList<>(coords.length / 2);
        for (int i = 0; i + 1 < coords.length; i += 2) {
            list.add(new int[]{coords[i], coords[i + 1]});
        }
        return list;
    }
}
