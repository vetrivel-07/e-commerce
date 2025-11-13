package com.example.E_commerce.service;

import com.example.E_commerce.entity.Order;
import com.example.E_commerce.entity.OrderItem;
import com.example.E_commerce.entity.OrderStatus;
import com.example.E_commerce.entity.Product;
import com.example.E_commerce.dto.PaymentRequest;
import com.example.E_commerce.dto.PaymentResponse;
import com.example.E_commerce.exeption.PaymentProcessingException;
import com.example.E_commerce.exeption.ResourceNotFoundException;
import com.example.E_commerce.repositories.OrderRepository;
import com.stripe.Stripe;
import com.stripe.model.PaymentIntent;
import com.stripe.param.PaymentIntentCreateParams;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentService {

    private final OrderRepository orderRepository;
    private final MessageService messageService;

    @Value("${stripe.api.key}")
    private String stripeApiKey;

    @Transactional
    public PaymentResponse processPayment(PaymentRequest request) {
        log.info("Processing payment for order: {}", request.getOrderId());

        try {
            Stripe.apiKey = stripeApiKey;

            // ✅ Safely fetch order or throw custom error
            Order order = orderRepository.findById(request.getOrderId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Order not found with id: " + request.getOrderId()
                    ));

            // ✅ Update status to processing
            order.setStatus(OrderStatus.PAYMENT_PROCESSING);
            orderRepository.save(order);

            // ✅ Create Stripe payment intent
            PaymentIntentCreateParams params = PaymentIntentCreateParams.builder()
                    .setAmount(request.getAmount().multiply(new java.math.BigDecimal("100")).longValue())
                    .setCurrency("usd")
                    .setPaymentMethod(request.getPaymentMethodId())
                    .setConfirm(true)
                    .setAutomaticPaymentMethods(
                            PaymentIntentCreateParams.AutomaticPaymentMethods.builder()
                                    .setEnabled(true)
                                    .setAllowRedirects(PaymentIntentCreateParams.AutomaticPaymentMethods.AllowRedirects.NEVER)
                                    .build()
                    )
                    .putMetadata("order_id", order.getId().toString())
                    .setDescription("Order #" + order.getId())
                    .build();

            PaymentIntent intent = PaymentIntent.create(params);

            PaymentResponse response = new PaymentResponse();
            response.setOrderId(order.getId().toString());

            if ("succeeded".equals(intent.getStatus())) {
                order.setStatus(OrderStatus.PAYMENT_COMPLETED);
                order.setPaymentId(intent.getId());
                orderRepository.save(order);

                response.setSuccess(true);
                response.setPaymentId(intent.getId());
                response.setMessage("Payment successful");

                log.info("✅ Payment successful for order: {}", order.getId());

                // send confirmation email
                messageService.sendOrderConfirmation(order);
            } else {
                order.setStatus(OrderStatus.PAYMENT_FAILED);
                orderRepository.save(order);

                response.setSuccess(false);
                response.setMessage("Payment failed: " + intent.getStatus());

                log.warn("⚠️ Payment failed for order: {} with status: {}", order.getId(), intent.getStatus());
            }

            return response;

        } catch (Exception e) {
            log.error("❌ Payment processing error for order: {}", request.getOrderId(), e);

            // Rollback and mark failed
            orderRepository.findById(request.getOrderId()).ifPresent(order -> {
                order.setStatus(OrderStatus.PAYMENT_FAILED);
                orderRepository.save(order);
            });

            throw new PaymentProcessingException("Payment processing error: " + e.getMessage());
        }
    }

    @Transactional
    public PaymentResponse refundPayment(Long orderId) {
        log.info("Processing refund for order: {}", orderId);

        try {
            Order order = orderRepository.findById(orderId)
                    .orElseThrow(() -> new ResourceNotFoundException("Order not found with id: " + orderId));

            if (!OrderStatus.PAYMENT_COMPLETED.equals(order.getStatus())) {
                throw new PaymentProcessingException("Order must be in PAYMENT_COMPLETED status for refund");
            }

            order.setStatus(OrderStatus.CANCELLED);
            orderRepository.save(order);

            // Restore product stock
            for (OrderItem item : order.getOrderItems()) {
                Product product = item.getProduct();
                product.setStock(product.getStock() + item.getQuantity());
            }

            messageService.sendRefundConfirmation(order);

            log.info("✅ Refund processed successfully for order: {}", orderId);

            return new PaymentResponse(true, null, "Refund processed successfully", orderId.toString());

        } catch (Exception e) {
            log.error("❌ Refund processing error for order: {}", orderId, e);
            throw new PaymentProcessingException("Refund failed: " + e.getMessage());
        }
    }
}
