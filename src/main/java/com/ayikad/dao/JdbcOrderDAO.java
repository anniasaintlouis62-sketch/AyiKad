package com.ayikad.dao;

import com.ayikad.model.Order;
import com.ayikad.model.OrderItem;
import javax.sql.DataSource;
import java.sql.*;

public class JdbcOrderDAO implements OrderDAO {
  private final DataSource ds;
  public JdbcOrderDAO(DataSource ds){ this.ds = ds; }

  @Override
  public long insert(Order order) throws Exception {
    String sqlOrder = "INSERT INTO orders (client_nom,client_tel,adresse,zone,total_articles,livraison,total_payer,status,moncash_mode) VALUES (?,?,?,?,?,?,?,'PENDING',?)";
    String sqlItem  = "INSERT INTO order_items (order_id,panier_id,qte,prix_unitaire) VALUES (?,?,?,?)";

    try(Connection c = ds.getConnection()){
      c.setAutoCommit(false);
      try(PreparedStatement ps = c.prepareStatement(sqlOrder, Statement.RETURN_GENERATED_KEYS)){
        ps.setString(1, order.clientNom);
        ps.setString(2, order.clientTel);
        ps.setString(3, order.adresse);
        ps.setString(4, order.zone);
        ps.setDouble(5, order.totalArticles);
        ps.setDouble(6, order.livraison);
        ps.setDouble(7, order.totalPayer);
        ps.setString(8, order.moncashMode); // "sandbox" | "live"
        ps.executeUpdate();

        long orderId;
        try(ResultSet keys = ps.getGeneratedKeys()){
          keys.next(); orderId = keys.getLong(1);
        }

        try(PreparedStatement psi = c.prepareStatement(sqlItem)){
          for (OrderItem it : order.items){
            psi.setLong(1, orderId);
            psi.setInt(2, it.panierId);
            psi.setInt(3, it.qte);
            psi.setDouble(4, it.prixUnitaire);
            psi.addBatch();
          }
          psi.executeBatch();
        }

        c.commit();
        return orderId;
      } catch(Exception e){ c.rollback(); throw e; }
    }
  }

  @Override
  public void markPaid(long orderId, String txnId, String mode) throws Exception {
    String sql = "UPDATE orders SET status='PAID', moncash_txn_id=?, moncash_mode=? WHERE id=?";
    try(Connection c = ds.getConnection(); PreparedStatement ps = c.prepareStatement(sql)){
      ps.setString(1, txnId);
      ps.setString(2, mode);
      ps.setLong(3, orderId);
      ps.executeUpdate();
    }
  }
}