package com.guochang.aicreatebackend.service;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.RuntimeUtil;
import cn.hutool.system.SystemUtil;
import com.guochang.aicreatebackend.config.MermaidConfig;
import com.guochang.aicreatebackend.model.dto.image.ImageData;
import com.guochang.aicreatebackend.model.dto.image.ImageRequest;
import com.guochang.aicreatebackend.model.enums.ImageMethodEnum;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.io.File;

import static com.guochang.aicreatebackend.constant.ArticleConstant.PICSUM_URL_TEMPLATE;

/**
 * Mermaid 流程图生成服务
 * 使用 mermaid-cli 将 Mermaid 代码转换为图片
 */
@Service
@Slf4j
public class MermaidService implements ImageSearchService {

    @Resource
    private MermaidConfig mermaidConfig;

    @Override
    public String searchImage(String keywords) {
        // 对于 Mermaid，keywords 就是 Mermaid 代码
        // 此方法已废弃，请使用 getImageData()
        ImageData imageData = generateDiagramData(keywords);
        // 返回 null，因为不再直接返回 URL
        return null;
    }

    @Override
    public String getImage(ImageRequest request) {
        // 此方法已废弃，请使用 getImageData()
        // 返回 null，上传逻辑由 ImageServiceStrategy 统一处理
        return null;
    }

    @Override
    public ImageData getImageData(ImageRequest request) {
        // 优先使用 prompt（Mermaid 代码），否则使用 keywords
        String mermaidCode = request.getEffectiveParam(true);
        return generateDiagramData(mermaidCode);
    }

    /**
     * 生成 Mermaid 图表数据
     *
     * @param mermaidCode Mermaid 代码
     * @return 图片字节数据，生成失败返回 null
     */
    public ImageData generateDiagramData(String mermaidCode) {
        if (mermaidCode == null || mermaidCode.trim().isEmpty()) {
            log.warn("Mermaid 代码为空");
            return null;
        }

        File tempInputFile = null;
        File tempOutputFile = null;

        try {
            // 创建临时输入文件
            tempInputFile = FileUtil.createTempFile("mermaid_input_", ".mmd", true);
            FileUtil.writeUtf8String(mermaidCode, tempInputFile);

            // 创建临时输出文件
            String outputExtension = "." + mermaidConfig.getOutputFormat();
            tempOutputFile = FileUtil.createTempFile("mermaid_output_", outputExtension, true);

            // 转换为图片
            convertMermaidToImage(tempInputFile, tempOutputFile);

            // 检查输出文件
            if (!tempOutputFile.exists() || tempOutputFile.length() == 0) {
                log.error("Mermaid CLI 执行失败，输出文件不存在或为空");
                return null;
            }

            // 读取图片字节数据
            byte[] imageBytes = FileUtil.readBytes(tempOutputFile);
            String mimeType = getMimeType(mermaidConfig.getOutputFormat());
            
            log.info("Mermaid 图表生成成功, size={} bytes", imageBytes.length);
            return ImageData.fromBytes(imageBytes, mimeType);

        } catch (Exception e) {
            log.error("Mermaid 图表生成异常", e);
            return null;
        } finally {
            // 清理临时文件
            if (tempInputFile != null) {
                FileUtil.del(tempInputFile);
            }
            if (tempOutputFile != null) {
                FileUtil.del(tempOutputFile);
            }
        }
    }

    /**
     * 根据输出格式获取 MIME 类型
     */
    private String getMimeType(String format) {
        return switch (format.toLowerCase()) {
            case "png" -> "image/png";
            case "svg" -> "image/svg+xml";
            case "pdf" -> "application/pdf";
            default -> "image/png";
        };
    }

    /**
     * 调用 Mermaid CLI 转换为图片
     */
    private void convertMermaidToImage(File inputFile, File outputFile) {
        try {
            // 获取配置的命令，支持 npx 方式
            String cliCommand = mermaidConfig.getCliCommand();
            String command;
            String[] cmdArray;

            if (cliCommand.contains("npx")) {
                // npx 方式：npx -y @mermaid-js/mermaid-cli
                // 需要分割命令构建数组
                command = cliCommand;
                cmdArray = buildNpxCommandArray(inputFile, outputFile);
            } else {
                // 传统方式：mmdc 或 mmdc.cmd
                command = SystemUtil.getOsInfo().isWindows() ? cliCommand + ".cmd" : cliCommand;
                cmdArray = buildTraditionalCommandArray(command, inputFile, outputFile);
            }

            log.info("执行 Mermaid CLI 命令: {}", command);
            log.debug("命令参数: {}", String.join(" ", cmdArray));

            // 执行命令
            ProcessBuilder pb = new ProcessBuilder(cmdArray);
            pb.redirectErrorStream(true);
            Process process = pb.start();

            // 等待命令执行完成
            boolean finished = process.waitFor(mermaidConfig.getTimeout(), java.util.concurrent.TimeUnit.MILLISECONDS);
            if (!finished) {
                process.destroyForcibly();
                throw new RuntimeException("Mermaid CLI 执行超时");
            }

            int exitCode = process.exitValue();
            if (exitCode != 0) {
                String output = new String(process.getInputStream().readAllBytes());
                throw new RuntimeException("Mermaid CLI 执行失败，退出码: " + exitCode + ", 输出: " + output);
            }

        } catch (Exception e) {
            log.error("执行 Mermaid CLI 失败", e);
            throw new RuntimeException("Mermaid CLI 执行失败: " + e.getMessage(), e);
        }
    }

    /**
     * 构建传统命令数组（mmdc）
     */
    private String[] buildTraditionalCommandArray(String command, File inputFile, File outputFile) {
        java.util.List<String> cmdList = new java.util.ArrayList<>();
        cmdList.add(command);
        cmdList.add("-i");
        cmdList.add(inputFile.getAbsolutePath());
        cmdList.add("-o");
        cmdList.add(outputFile.getAbsolutePath());
        cmdList.add("-b");
        cmdList.add(mermaidConfig.getBackgroundColor());

        if (mermaidConfig.getWidth() != null && mermaidConfig.getWidth() > 0) {
            cmdList.add("-w");
            cmdList.add(String.valueOf(mermaidConfig.getWidth()));
        }

        return cmdList.toArray(new String[0]);
    }

    /**
     * 构建 npx 命令数组
     */
    private String[] buildNpxCommandArray(File inputFile, File outputFile) {
        java.util.List<String> cmdList = new java.util.ArrayList<>();
        cmdList.add(getNpxCommand());
        cmdList.add("-y");
        cmdList.add("@mermaid-js/mermaid-cli");
        cmdList.add("-i");
        cmdList.add(inputFile.getAbsolutePath());
        cmdList.add("-o");
        cmdList.add(outputFile.getAbsolutePath());
        cmdList.add("-b");
        cmdList.add(mermaidConfig.getBackgroundColor());

        if (mermaidConfig.getWidth() != null && mermaidConfig.getWidth() > 0) {
            cmdList.add("-w");
            cmdList.add(String.valueOf(mermaidConfig.getWidth()));
        }

        return cmdList.toArray(new String[0]);
    }

    @Override
    public ImageMethodEnum getMethod() {
        return ImageMethodEnum.MERMAID;
    }

    @Override
    public String getFallbackImage(int position) {
        return String.format(PICSUM_URL_TEMPLATE, position);
    }

    @Override
    public boolean isAvailable() {
        try {
            String cliCommand = mermaidConfig.getCliCommand();

            if (cliCommand.contains("npx")) {
                // npx 方式：检查 node 和 npx 是否可用
                return checkNpxAvailable();
            } else {
                // 传统方式：检查 mmdc 是否已安装
                String command = SystemUtil.getOsInfo().isWindows() ? cliCommand + ".cmd" : cliCommand;
                String checkCmd = command + " --version";
                String version = RuntimeUtil.execForStr(checkCmd);
                log.info("Mermaid CLI 版本: {}", version);
                return version != null && !version.isEmpty();
            }
        } catch (Exception e) {
            log.warn("Mermaid CLI 不可用: {}", e.getMessage());
            return false;
        }
    }

    /**
     * 检查 npx 是否可用
     */
    private boolean checkNpxAvailable() {
        try {
            String npxCmd = SystemUtil.getOsInfo().isWindows() ? "npx.cmd" : "npx";

            // 检查 node 是否安装
            String nodeCmd = SystemUtil.getOsInfo().isWindows() ? "node.exe" : "node";
            ProcessBuilder nodePb = new ProcessBuilder(nodeCmd, "--version");
            Process nodeProcess = nodePb.start();
            boolean nodeFinished = nodeProcess.waitFor(5, java.util.concurrent.TimeUnit.SECONDS);
            if (!nodeFinished || nodeProcess.exitValue() != 0) {
                log.warn("Node.js 不可用，无法使用 npx 运行 Mermaid CLI");
                return false;
            }
            String nodeVersion = new String(nodeProcess.getInputStream().readAllBytes()).trim();
            log.info("Node.js 版本: {}", nodeVersion);

            // 检查 npx 是否可用
            ProcessBuilder npxPb = new ProcessBuilder(npxCmd, "--version");
            Process npxProcess = npxPb.start();
            boolean npxFinished = npxProcess.waitFor(5, java.util.concurrent.TimeUnit.SECONDS);
            if (!npxFinished || npxProcess.exitValue() != 0) {
                log.warn("npx 不可用");
                return false;
            }

            log.info("npx 可用，Mermaid CLI 将通过 npx 运行");
            return true;
        } catch (Exception e) {
            log.warn("检查 npx 可用性失败: {}", e.getMessage());
            return false;
        }
    }

    /**
     * 获取 npx 命令（Windows 下需要 .cmd 后缀）
     */
    private String getNpxCommand() {
        return SystemUtil.getOsInfo().isWindows() ? "npx.cmd" : "npx";
    }
}
