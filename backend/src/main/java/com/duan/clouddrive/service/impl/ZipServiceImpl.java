package com.duan.clouddrive.service.impl;

import com.duan.clouddrive.service.StorageService;
import com.duan.clouddrive.service.ZipItem;
import com.duan.clouddrive.service.ZipService;
import com.duan.clouddrive.service.ZipSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.io.OutputStream;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ZipServiceImpl implements ZipService {

    private final StorageService storageService;

    @Override
    public void writeZip(List<ZipItem> items, OutputStream outputStream) {
        ZipSupport.write(items, storageService, outputStream);
    }
}