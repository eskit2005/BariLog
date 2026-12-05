package com.barilog.mappers;

import com.barilog.dtos.response.BudgetAllocationResponse;
import com.barilog.dtos.response.BudgetCategoryResponse;
import com.barilog.dtos.response.ExpenseResponse;
import com.barilog.entities.BudgetAllocation;
import com.barilog.entities.BudgetCategory;
import com.barilog.entities.Expense;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface ExpenseMapper {

    @Mapping(source = "building.id", target = "buildingId")
    BudgetCategoryResponse toCategoryResponse(BudgetCategory category);

    @Mapping(source = "building.id", target = "buildingId")
    @Mapping(source = "category.id", target = "categoryId")
    @Mapping(source = "category.name", target = "categoryName")
    @Mapping(source = "category.isActive", target = "categoryActive")
    @Mapping(source = "createdBy.name", target = "createdByName")
    @Mapping(source = "updatedBy.name", target = "updatedByName")
    BudgetAllocationResponse toAllocationResponse(BudgetAllocation allocation);

    @Mapping(source = "building.id", target = "buildingId")
    @Mapping(source = "category.id", target = "categoryId")
    @Mapping(source = "category.name", target = "categoryName")
    @Mapping(source = "category.isActive", target = "categoryActive")
    @Mapping(source = "createdBy.name", target = "createdByName")
    @Mapping(source = "updatedBy.name", target = "updatedByName")
    ExpenseResponse toExpenseResponse(Expense expense);
}
