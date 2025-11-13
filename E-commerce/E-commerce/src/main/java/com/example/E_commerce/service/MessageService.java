package com.example.E_commerce.service;

import com.example.E_commerce.entity.Order;
import com.example.E_commerce.entity.OrderItem;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class MessageService {

    private final JavaMailSender mailSender;

    @Async
    public void sendOrderConfirmation(Order order) {
        try {
            log.info("Sending order confirmation email to: {}", order.getUser().getEmail());

            SimpleMailMessage message = new SimpleMailMessage();
            message.setTo(order.getUser().getEmail());
            message.setSubject("Order Confirmation - Order #" + order.getId());
            message.setText(buildOrderConfirmationMessage(order));

            mailSender.send(message);

            log.info("Order confirmation email sent successfully to: {}", order.getUser().getEmail());
        } catch (Exception e) {
            log.error("Failed to send order confirmation email to: {}", order.getUser().getEmail(), e);
        }
    }

    @Async
    public void sendOrderShipped(Order order, String trackingNumber) {
        try {
            log.info("Sending shipment notification email to: {}", order.getUser().getEmail());

            SimpleMailMessage message = new SimpleMailMessage();
            message.setTo(order.getUser().getEmail());
            message.setSubject("Your Order Has Been Shipped - Order #" + order.getId());
            message.setText("Dear " + order.getUser().getName() + ",\n\n" +
                    "Your order #" + order.getId() + " has been shipped!\n" +
                    "Tracking Number: " + trackingNumber + "\n\n" +
                    "Shipping Address:\n" + order.getShippingAddress() + "\n\n" +
                    "Thank you for shopping with us!");

            mailSender.send(message);

            log.info("Shipment notification email sent successfully");
        } catch (Exception e) {
            log.error("Failed to send shipment notification email", e);
        }
    }

    @Async
    public void sendRefundConfirmation(Order order) {
        try {
            log.info("Sending refund confirmation email to: {}", order.getUser().getEmail());

            SimpleMailMessage message = new SimpleMailMessage();
            message.setTo(order.getUser().getEmail());
            message.setSubject("Refund Processed - Order #" + order.getId());
            message.setText("Dear " + order.getUser().getName() + ",\n\n" +
                    "Your refund for order #" + order.getId() + " has been processed.\n" +
                    "Amount: $" + order.getTotalAmount() + "\n\n" +
                    "Please allow 5-7 business days for the refund to appear in your account.\n\n" +
                    "If you have any questions, please contact our customer support.");

            mailSender.send(message);

            log.info("Refund confirmation email sent successfully");
        } catch (Exception e) {
            log.error("Failed to send refund confirmation email", e);
        }
    }

    @Async
    public void sendWelcomeEmail(String email, String name) {
        try {
            log.info("Sending welcome email to: {}", email);

            SimpleMailMessage message = new SimpleMailMessage();
            message.setTo(email);
            message.setSubject("Welcome to Our E-Commerce Store!");
            message.setText("Dear " + name + ",\n\n" +
                    "Thank you for registering with us!\n\n" +
                    "We're excited to have you as part of our community.\n" +
                    "Start shopping now and enjoy exclusive deals!\n\n" +
                    "Best regards,\nE-Commerce Team");

            mailSender.send(message);

            log.info("Welcome email sent successfully");
        } catch (Exception e) {
            log.error("Failed to send welcome email", e);
        }
    }

    private String buildOrderConfirmationMessage(Order order) {
        StringBuilder sb = new StringBuilder();
        sb.append("Dear ").append(order.getUser().getName()).append(",\n\n");
        sb.append("Thank you for your order!\n\n");
        sb.append("Order Details:\n");
        sb.append("=================\n");
        sb.append("Order ID: #").append(order.getId()).append("\n");
        sb.append("Order Date: ").append(order.getOrderDate()).append("\n");
        sb.append("Payment ID: ").append(order.getPaymentId()).append("\n\n");

        sb.append("Items Ordered:\n");
        sb.append("-----------------\n");

        for (OrderItem item : order.getOrderItems()) {
            sb.append(String.format("%-30s x %-3d $%.2f\n",
                    item.getProduct().getName(),
                    item.getQuantity(),
                    item.getPrice()));
        }

        sb.append("\n=================\n");
        sb.append(String.format("Total Amount: $%.2f\n\n", order.getTotalAmount()));

        sb.append("Shipping Address:\n");
        sb.append(order.getShippingAddress()).append("\n\n");

        sb.append("We'll send you another email when your order ships.\n\n");
        sb.append("Thank you for shopping with us!\n\n");
        sb.append("Best regards,\nE-Commerce Team");

        return sb.toString();
    }
}
