package com.edunex.backend.repository;

import com.edunex.backend.entity.Basket;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BasketRepository extends JpaRepository<Basket, Long> {

    List<Basket> findByClassIdOrderBySemesterAscNameAsc(Long classId);

    List<Basket> findByClassIdAndSemester(Long classId, String semester);
}