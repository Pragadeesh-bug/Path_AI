package com.pathaccessibility.entity;

import com.pathaccessibility.enums.NodeCategory;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "campus_nodes")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CampusNode {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String code;

    @Column(nullable = false, length = 140)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private NodeCategory category;

    @Column(nullable = false)
    private double latitude;

    @Column(nullable = false)
    private double longitude;

    @Column(length = 400)
    private String description;

    @Column(length = 140)
    private String campusName;

    /**
     * Nullable Boolean: true = step-free entrance, false = not accessible, null = unknown.
     */
    private Boolean accessibleEntrance;
}
