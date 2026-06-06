package com.stadium.controller;

import cn.hutool.core.util.StrUtil;
import com.stadium.dto.Result;
import com.stadium.utils.AliOssUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import javax.annotation.Resource;
import java.io.IOException;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("upload")
public class UploadController {
    @Resource
    private AliOssUtil aliOssUtil;

    @PostMapping("blog")
    public Result uploadImage(@RequestParam("file") MultipartFile image) {
        try {
            // 1. 获取原始文件名
            String originalFilename = image.getOriginalFilename();
            if (StrUtil.isBlank(originalFilename)) {
                return Result.fail("文件名不能为空");
            }

            // 2. 生成 OSS 存储的对象名 (Key)
            // 依然保留层级结构，方便在 OSS 控制台按目录查看
            String objectName = createOssPath(originalFilename);

            // 3. 调用工具类上传
            // 注意：你定义的 upload 接收 byte[]，所以用 image.getBytes()
            String url = aliOssUtil.upload(image.getBytes(), objectName);

            log.debug("文件上传成功，访问路径：{}", url);

            // 4. 返回结果
            // 注意：智慧场馆前端通常需要存储这个名字来回显或保存到数据库
            // 如果前端支持完整 URL，直接返回 url；如果前端需要相对路径，则返回 objectName
            return Result.ok(url);
        } catch (IOException e) {
            log.error("文件上传失败", e);
            throw new RuntimeException("文件上传失败", e);
        }
    }

    @GetMapping("/blog/delete")
    public Result deleteBlogImg(@RequestParam("name") String filename) {
        aliOssUtil.delete(filename);
        log.info("准备删除文件：{}", filename);
        return Result.ok();
    }

    private String createOssPath(String originalFilename) {
        // 获取后缀
        String suffix = StrUtil.subAfter(originalFilename, ".", true);
        // 生成唯一标识
        String name = UUID.randomUUID().toString();
        // 计算 hash 目录分级
        int hash = name.hashCode();
        int d1 = hash & 0xF;
        int d2 = (hash >> 4) & 0xF;

        // 生成 OSS Key，例如: blogs/1/12/uuid.jpg
        // 注意：OSS 的 Key 开头不需要 /
        return StrUtil.format("blogs/{}/{}/{}.{}", d1, d2, name, suffix);
    }
}

