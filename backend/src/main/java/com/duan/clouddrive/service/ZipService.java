package com.duan.clouddrive.service;

import java.io.OutputStream;
import java.util.List;

/** H1/H2：文件夹与批量文件打包下载。 */
public interface ZipService {

    void writeZip(List<ZipItem> items, OutputStream outputStream);
}