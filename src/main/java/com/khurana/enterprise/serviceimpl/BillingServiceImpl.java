package com.khurana.enterprise.serviceimpl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.khurana.enterprise.dto.BillCreationDto;
import com.khurana.enterprise.dto.BillCreationDto.ProductBill;
import com.khurana.enterprise.entity.BillEntity;
import com.khurana.enterprise.entity.CustomerEntity;
import com.khurana.enterprise.entity.ProductDetails;
import com.khurana.enterprise.entity.SaleEntity;
import com.khurana.enterprise.entity.StockEntity;
import com.khurana.enterprise.exception.InsufficientStockException;
import com.khurana.enterprise.exception.InvalidRequestException;
import com.khurana.enterprise.exception.ProductNotFoundException;
import com.khurana.enterprise.repository.BillRepository;
import com.khurana.enterprise.repository.SaleRepository;
import com.khurana.enterprise.repository.StockRepository;
import com.khurana.enterprise.service.BillingService;
import com.khurana.enterprise.service.CustomerService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class BillingServiceImpl implements BillingService {

	private final StockRepository stockRepo;
	private final BillRepository billRepo;
	private final SaleRepository saleRepo;
	private final CustomerService customerService;

	@Override
	@Transactional
	public BillEntity createBill(String shopName, BillCreationDto request, boolean gstApplied, String customerGstNumber, boolean skipStockCheck, Long customerId) {

		log.info("Creating bill for shop: {} | skipStockCheck: {}", shopName, skipStockCheck);
		validateRequest(request);

		// Fetch customer by ID if provided
		CustomerEntity customer;
		if (customerId != null) {
			customer = customerService.getCustomerById(customerId)
					.orElseThrow(() -> new InvalidRequestException("Customer with ID " + customerId + " not found."));
		} else {
			// Fetch or create customer by shop name
			List<CustomerEntity> customers = customerService.searchCustomersByShopName(shopName);
			if (customers.isEmpty()) {
				throw new InvalidRequestException("Customer not found. Please provide customer details to create a new customer.");
			} else if (customers.size() > 1) {
				throw new InvalidRequestException("Multiple customers found with the same shop name. Please refine your search by providing customer ID.");
			} else {
				customer = customers.get(0);
			}
		}

		double totalAmount = 0;
		int serialNo = 1;
		List<ProductDetails> productList = new ArrayList<>();
		List<StockEntity> stocksToUpdate = new ArrayList<>();
		List<SaleEntity> salesToSave = new ArrayList<>();

		for (ProductBill product : request.getProdcuts()) {
			StockEntity stock = fetchStock(product);

			if (!skipStockCheck) {
				deductStock(stock, product);
				stocksToUpdate.add(stock);
			}

			double grossAmount = product.getPrice() * product.getQty();
			double amount = calculateAmount(grossAmount, stock, gstApplied);
			salesToSave.add(buildSaleEntity(product, shopName, amount));
			productList.add(buildProductDetails(product, stock, grossAmount, amount, serialNo++));

			log.info("Current total amount for bill: {}", totalAmount);
			totalAmount += amount;
		}

		// Create and save the bill
		BillEntity bill = new BillEntity();
		bill.setShopName(shopName);
		bill.setCustomer(customer);
		bill.setProducts(productList);
		bill.setTotalAmount(totalAmount);
		bill.setGstApplied(gstApplied);
		bill.setCustomerGstNumber(customerGstNumber);
		billRepo.save(bill);

		// Update stock and save sales
		stockRepo.saveAll(stocksToUpdate);
		saleRepo.saveAll(salesToSave);

		return bill;
	}

	private void validateRequest(BillCreationDto request) {
		if (request == null || request.getProdcuts() == null || request.getProdcuts().isEmpty()) {
			throw new InvalidRequestException("Bill must contain at least one product");
		}
	}

	private StockEntity fetchStock(ProductBill product) {
		StockEntity stock = stockRepo.findByNameAndSellingPrice(product.getProductName(), product.getPrice());
		if (stock == null) {
			throw new ProductNotFoundException("Product not found: " + product.getProductName() + " at price " + product.getPrice());
		}
		return stock;
	}

	private void deductStock(StockEntity stock, ProductBill product) {
		log.info("Checking stock for product: {} | Requested: {} | Available: {}", product.getProductName(), product.getQty(), stock.getQuantity());

		if (stock.getQuantity() < product.getQty()) {
			throw new InsufficientStockException("Insufficient stock for '" + product.getProductName() + "'. Available: " + stock.getQuantity() + ", Requested: " + product.getQty());
		}

		log.info("Deducting stock for product: {} | Quantity to Deduct: {}", product.getProductName(), product.getQty());
		stock.setQuantity(stock.getQuantity() - product.getQty());
		recalculateBoxes(stock);
	}

	private void recalculateBoxes(StockEntity stock) {
		if (stock.getPcsPerBox() <= 0) {
			return;
		}
		log.info("Calculating box and loose pieces for product: {} | Remaining: {} | PcsPerBox: {}", stock.getName(), stock.getQuantity(), stock.getPcsPerBox());
		stock.setBox(stock.getQuantity() / stock.getPcsPerBox());
		stock.setLoosePcs(stock.getQuantity() % stock.getPcsPerBox());
		log.info("Updated stock: {} | Box: {} | Loose Pieces: {}", stock.getName(), stock.getBox(), stock.getLoosePcs());
	}

	private double calculateAmount(double grossAmount, StockEntity stock, boolean gst) {
		double amount = grossAmount;
		if (gst && stock.getCGstRate() > 0 && stock.getSGstRate()>0) {

			double cGstAmount = grossAmount * (stock.getCGstRate() / 100);
			double sGstAmount = grossAmount * (stock.getSGstRate() / 100);

			amount = grossAmount + cGstAmount + sGstAmount;

			log.info(
					"Applying GST for product: {} | CGST: {}% | SGST: {}% | Gross: {} | Final: {}",
					stock.getName(),
					stock.getCGstRate(),
					stock.getSGstRate(),
					grossAmount,
					amount
			);
		}
		return amount;
	}

	private SaleEntity buildSaleEntity(ProductBill product, String shopName, double amount) {
		SaleEntity sale = new SaleEntity();
		sale.setProductName(product.getProductName());
		sale.setPrice(product.getPrice());
		sale.setMrp(product.getMrp());
		sale.setQuantity(product.getQty());
		sale.setTotalAmount(amount);
		sale.setShopName(shopName);
		sale.setSaleDate(LocalDate.now());
		return sale;
	}

	private ProductDetails buildProductDetails(ProductBill product, StockEntity stock, double grossAmount, double amount, int serialNo) {
		log.info("Adding product to bill: {} | Quantity: {} | GrossAmount: {} | Amount: {}", product.getProductName(), product.getQty(), grossAmount, amount);
		ProductDetails productDetails = new ProductDetails();
		productDetails.setSerialNo(serialNo);
		productDetails.setProductName(product.getProductName());
		productDetails.setPrice(product.getPrice());
		productDetails.setMrp(product.getMrp());
		productDetails.setGrossAmount(grossAmount);
		productDetails.setCGstRate(stock.getCGstRate());

		productDetails.setSGstRate(stock.getSGstRate());
		productDetails.setAmount(amount);
		productDetails.setQuantity(product.getQty());
		productDetails.setHsnCode(stock.getHsnCode());
		return productDetails;
	}
}
