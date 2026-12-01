package com.example.tradelens.csv.adapter;


import com.example.tradelens.dto.NormalizedExecutionRow;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

public interface ExecutionCsvAdapter {

    boolean supports(MultipartFile file) throws IOException;

    List<NormalizedExecutionRow> parse(MultipartFile file) throws IOException;

}
