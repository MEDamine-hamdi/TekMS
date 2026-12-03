package com.edunex.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** How grade complaints work in this institution. */
@Entity
@Table(name = "complaint_rules")
@Getter
@Setter
@NoArgsConstructor
@org.hibernate.annotations.Filter(name = "tenantFilter")
public class ComplaintRules extends com.edunex.backend.tenant.TenantOwned {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Days after the publication of the results during which a complaint is accepted. 0 = no limit. */
    @Column(name = "window_days", nullable = false)
    private int windowDays = 7;

    /** Complaints in progress allowed at the same time for one student. */
    @Column(name = "max_open", nullable = false)
    private int maxOpen = 3;
}