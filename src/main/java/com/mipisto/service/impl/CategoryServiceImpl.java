package com.mipisto.service.impl;

import com.mipisto.dto.CategoryDto;
import com.mipisto.exception.ResourceNotFoundException;
import com.mipisto.repository.CategoryRepository;
import com.mipisto.service.CategoryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class CategoryServiceImpl implements CategoryService {

    private final CategoryRepository categoryRepository;

    public CategoryServiceImpl(CategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    @Override
    public List<CategoryDto> findAll() {
        return categoryRepository.findAllByOrderByNameAsc().stream().map(CategoryDto::from).toList();
    }

    @Override
    public CategoryDto findById(Long id) {
        return categoryRepository.findById(id)
                .map(CategoryDto::from)
                .orElseThrow(() -> new ResourceNotFoundException("Category", id));
    }
}
