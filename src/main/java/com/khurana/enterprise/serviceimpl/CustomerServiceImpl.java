package com.khurana.enterprise.serviceimpl;

import com.khurana.enterprise.entity.CustomerEntity;
import com.khurana.enterprise.exception.InvalidRequestException;
import com.khurana.enterprise.repository.CustomerRepository;
import com.khurana.enterprise.service.CustomerService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Transactional
public class CustomerServiceImpl implements CustomerService {

    private final CustomerRepository customerRepository;

    @Override
    public List<CustomerEntity> searchCustomersByShopName(String shopName) {
        return customerRepository.findByShopNameContainingIgnoreCase(shopName.trim());
    }

    @Override
    public Optional<CustomerEntity> getCustomerById(Long id) {
        return customerRepository.findById(id);
    }

    @Override
    public CustomerEntity createCustomer(CustomerEntity customer) {

        boolean exists = customerRepository.existsByShopNameAndMobileNumber(
                customer.getShopName(),
                customer.getMobileNumber()
        );

        if (exists) {
            throw new InvalidRequestException(
                    "Customer already exists with shop name: " + customer.getShopName()
            );
        }

        return customerRepository.save(customer);
    }

    @Override
    public CustomerEntity updateCustomer(Long id, CustomerEntity customer) {
        Optional<CustomerEntity> existingCustomer = customerRepository.findById(id);
        if (existingCustomer.isEmpty()) {
            throw new IllegalArgumentException("Customer with ID " + id + " not found.");
        }
        CustomerEntity updatedCustomer = existingCustomer.get();
        updatedCustomer.setShopName(customer.getShopName());
        updatedCustomer.setCustomerName(customer.getCustomerName());
        updatedCustomer.setMobileNumber(customer.getMobileNumber());
        updatedCustomer.setAddress(customer.getAddress());
        updatedCustomer.setGstNumber(customer.getGstNumber());
        return customerRepository.save(updatedCustomer);
    }

    @Override
    public List<CustomerEntity> getAllCustomers() {
        return customerRepository.findAll();
    }
}
