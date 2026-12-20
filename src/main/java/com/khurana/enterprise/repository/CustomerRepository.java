package com.khurana.enterprise.repository;

import com.khurana.enterprise.entity.CustomerEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CustomerRepository extends JpaRepository<CustomerEntity, Long> {

    @Query("SELECT c FROM CustomerEntity c WHERE LOWER(c.shopName) LIKE LOWER(CONCAT('%', :shopName, '%'))")
    List<CustomerEntity> findByShopNameContainingIgnoreCase(@Param("shopName") String shopName);

    boolean existsByShopNameAndMobileNumber(String shopName, String mobileNumber);
    Optional<CustomerEntity> findById(Long id);
}
