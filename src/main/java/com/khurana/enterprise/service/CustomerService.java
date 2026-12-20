package com.khurana.enterprise.service;

import com.khurana.enterprise.entity.CustomerEntity;
import java.util.List;
import java.util.Optional;

public interface CustomerService {

    List<CustomerEntity> searchCustomersByShopName(String shopName);

    Optional<CustomerEntity> getCustomerById(Long id);

    CustomerEntity createCustomer(CustomerEntity customer);

    CustomerEntity updateCustomer(Long id, CustomerEntity customer);

    List<CustomerEntity> getAllCustomers();
}
