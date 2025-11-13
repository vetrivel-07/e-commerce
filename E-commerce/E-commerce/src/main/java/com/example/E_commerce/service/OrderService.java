package com.example.E_commerce.service;

import com.example.E_commerce.entity.*;
import com.example.E_commerce.dto.OrderItemRequest;
import com.example.E_commerce.dto.OrderRequest;
import com.example.E_commerce.exeption.InsufficientStockException;
import com.example.E_commerce.exeption.ResourceNotFoundException;
import com.example.E_commerce.repositories.OrderRepository;
import com.example.E_commerce.repositories.ProductRepository;
import com.example.E_commerce.repositories.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderService {

    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final MessageService messageService;

    @Transactional
    public Order createOrder(OrderRequest request) {
        log.info("Creating order for user: {}", request.getUserId());

        User user = userRepository.findById(request.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + request.getUserId()));

        Order order = new Order();
        order.setUser(user);
        order.setStatus(OrderStatus.PENDING);
        order.setShippingAddress(request.getShippingAddress());

        BigDecimal total = BigDecimal.ZERO;

        for (OrderItemRequest itemRequest : request.getItems()) {
            Product product = productRepository.findById(itemRequest.getProductId())
                    .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + itemRequest.getProductId()));

            if (product.getStock() < itemRequest.getQuantity()) {
                throw new InsufficientStockException("Insufficient stock for product: " + product.getName() +
                        ". Available: " + product.getStock() + ", Requested: " + itemRequest.getQuantity());
            }

            OrderItem orderItem = new OrderItem();
            orderItem.setProduct(product);
            orderItem.setQuantity(itemRequest.getQuantity());
            orderItem.setPrice(product.getPrice().multiply(new BigDecimal(itemRequest.getQuantity())));

            order.addOrderItem(orderItem);
            total = total.add(orderItem.getPrice());

            // Update stock
            product.setStock(product.getStock() - itemRequest.getQuantity());
            productRepository.save(product);

            log.info("Added product {} to order, quantity: {}", product.getName(), itemRequest.getQuantity());
        }

        order.setTotalAmount(total);
        Order savedOrder = orderRepository.save(order);

        log.info("Order created successfully with ID: {}, Total: {}", savedOrder.getId(), total);

        return savedOrder;
    }

    public Order getOrder(Long orderId) {
        return (Order) orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with id: " + orderId));
    }

    public List<Order> getUserOrders(Long userId) {
        if (!userRepository.existsById(userId)) {
            throw new ResourceNotFoundException("User not found with id: " + userId);
        }
        return orderRepository.findUserOrdersOrderedByDate(userId);
    }

    public List<Order> getAllOrders() {
        return orderRepository.findAll();
    }

    @Transactional
    public Order updateOrderStatus(Long orderId, OrderStatus status) {
        log.info("Updating order {} status to: {}", orderId, status);

        Order order = getOrder(orderId);
        order.setStatus(status);
        Order updatedOrder = orderRepository.save(order);

        // Send notification if shipped
        if (status == OrderStatus.SHIPPED) {
            messageService.sendOrderShipped(order, "TRACK" + orderId + "XYZ");
        }

        return updatedOrder;
    }

    @Transactional
    public void cancelOrder(Long orderId) {
        log.info("Cancelling order: {}", orderId);

        Order order = getOrder(orderId);

        if (order.getStatus() == OrderStatus.DELIVERED || order.getStatus() == OrderStatus.SHIPPED) {
            throw new IllegalStateException("Cannot cancel order that is already shipped or delivered");
        }

        // Restore stock
        for (OrderItem item : order.getOrderItems()) {
            Product product = item.getProduct();
            product.setStock(product.getStock() + item.getQuantity());
            productRepository.save(product);
        }

        order.setStatus(OrderStatus.CANCELLED);
        orderRepository.save(order);

        log.info("Order cancelled successfully: {}", orderId);
    }
}
