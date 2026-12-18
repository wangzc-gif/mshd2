package com.mshd2.model;

import java.util.List;

public record ImportReport(int total, int created, int updated, int failed, List<ImportError> errors) {
}
