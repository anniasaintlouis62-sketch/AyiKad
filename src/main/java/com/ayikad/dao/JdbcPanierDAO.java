package com.ayikad.dao;

import com.ayikad.model.Panier;
import javax.sql.DataSource;
import java.sql.*;
import java.util.*;

public class JdbcPanierDAO implements PanierDAO {
  private final DataSource ds;
  public JdbcPanierDAO(DataSource ds){ this.ds = ds; }

  private Panier map(ResultSet rs) throws SQLException {
    return new Panier(
      rs.getInt("id"),
      rs.getString("nom"),
      rs.getString("description"),
      rs.getDouble("prix"),
      rs.getString("categorie"),
      rs.getString("image_url")
    );
  }

  @Override public List<Panier> findAll() throws Exception {
    String sql = "SELECT * FROM paniers ORDER BY id";
    try(Connection c = ds.getConnection(); PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()){
      List<Panier> list = new ArrayList<>();
      while(rs.next()) list.add(map(rs));
      return list;
    }
  }

  @Override public List<Panier> findByCategorie(String categorie) throws Exception {
    String sql = "SELECT * FROM paniers WHERE categorie=? ORDER BY id";
    try(Connection c = ds.getConnection(); PreparedStatement ps = c.prepareStatement(sql)){
      ps.setString(1, categorie);
      try(ResultSet rs = ps.executeQuery()){
        List<Panier> list = new ArrayList<>();
        while(rs.next()) list.add(map(rs));
        return list;
      }
    }
  }

  @Override public Panier findById(int id) throws Exception {
    String sql = "SELECT * FROM paniers WHERE id=?";
    try(Connection c = ds.getConnection(); PreparedStatement ps = c.prepareStatement(sql)){
      ps.setInt(1, id);
      try(ResultSet rs = ps.executeQuery()){
        return rs.next() ? map(rs) : null;
      }
    }
  }
}