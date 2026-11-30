package com.duan.clouddrive.service;

/** ZIP 打包条目：相对路径 + 对象键。 */
public record ZipItem(String path, String objectKey) {
}