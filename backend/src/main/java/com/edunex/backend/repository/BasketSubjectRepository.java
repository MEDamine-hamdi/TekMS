package com.edunex.backend.repository;

import com.edunex.backend.entity.BasketSubject;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface BasketSubjectRepository extends JpaRepository<BasketSubject, Long> {

    List<BasketSubject> findByBasketId(Long basketId);

    List<BasketSubject> findByBasketIdIn(Collection<Long> basketIds);
}