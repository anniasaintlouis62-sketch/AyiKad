package com.ayikad.dao;

import java.util.List;
import com.ayikad.model.Panier;

public interface PanierDAO {
  List<Panier> findAll() throws Exception;
  List<Panier> findByCategorie(String categorie) throws Exception;
  Panier findById(int id) throws Exception;
}
