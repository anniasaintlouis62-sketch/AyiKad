package com.ayikad.dao;
import com.ayikad.model.Order;

public interface OrderDAO {
  long insert(Order order) throws Exception;
  void markPaid(long orderId, String txnId, String mode) throws Exception;
}