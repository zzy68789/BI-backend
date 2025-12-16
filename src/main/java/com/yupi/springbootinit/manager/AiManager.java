package com.yupi.springbootinit.manager;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.exception.BusinessException;
import okhttp3.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

/**
 * 用于对接 AI 平台（阿里通义千问 - OpenAI 兼容模式）
 * 参考 langchain4j 的调用方式
 */
@Service
public class AiManager {

    @Value("${ai.qianwen.base-url}")
    private String baseUrl;

    @Value("${ai.qianwen.api-key}")
    private String apiKey;

    @Value("${ai.qianwen.model:qwen3-max}")
    private String model;

    private final OkHttpClient client = new OkHttpClient.Builder()
            .connectTimeout(60, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build();

    /**
     * AI 对话（通义千问 - OpenAI 兼容模式）
     *
     * @param systemMessage 系统消息（用于设定 AI 角色）
     * @param userMessage   用户消息
     * @return AI 回复内容
     */
    public String doChat(String systemMessage, String userMessage) {
        // 构建请求体（OpenAI 格式）
        JSONObject requestBody = new JSONObject();
        requestBody.set("model", model);
        
        JSONArray messages = new JSONArray();
        
        // 系统消息
        JSONObject systemMsg = new JSONObject();
        systemMsg.set("role", "system");
        systemMsg.set("content", systemMessage);
        messages.add(systemMsg);
        
        // 用户消息
        JSONObject userMsg = new JSONObject();
        userMsg.set("role", "user");
        userMsg.set("content", userMessage);
        messages.add(userMsg);
        
        requestBody.set("messages", messages);

        // 构建 HTTP 请求
        Request request = new Request.Builder()
                .url(baseUrl + "/chat/completions")
                .addHeader("Authorization", "Bearer " + apiKey)
                .addHeader("Content-Type", "application/json")
                .post(RequestBody.create(
                        MediaType.parse("application/json"),
                        requestBody.toString()
                ))
                .build();

        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                String errorBody = response.body() != null ? response.body().string() : "无响应内容";
                throw new BusinessException(ErrorCode.SYSTEM_ERROR, "AI 调用失败: " + errorBody);
            }

            String responseBody = response.body().string();
            JSONObject jsonResponse = JSONUtil.parseObj(responseBody);
            
            // 解析 OpenAI 格式的响应
            JSONArray choices = jsonResponse.getJSONArray("choices");
            if (choices == null || choices.isEmpty()) {
                throw new BusinessException(ErrorCode.SYSTEM_ERROR, "AI 响应为空");
            }
            
            JSONObject choice = choices.getJSONObject(0);
            JSONObject message = choice.getJSONObject("message");
            return message.getStr("content");
            
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "AI 调用异常: " + e.getMessage());
        }
    }

    /**
     * AI 对话（简化版，使用默认系统提示词）
     *
     * @param userMessage 用户消息
     * @return AI 回复内容
     */
    public String doChat(String userMessage) {
        String systemPrompt = "你是一个数据分析师和前端开发专家，接下来我会按照以下固定格式给你提供内容：\n" +
                "分析需求：\n{数据分析的需求或者目标}\n" +
                "原始数据：\n{csv格式的原始数据，用,作为分隔符}\n" +
                "请根据这两部分内容，按照以下指定格式生成内容（此外不要输出任何多余的开头、结尾、注释）\n" +
                "【【【【【\n" +
                "{前端 Echarts V5 的 option 配置对象，必须是标准JSON格式（所有key用双引号包裹，字符串值用双引号），不要生成任何多余的内容，比如注释和代码块标记}\n" +
                "【【【【【\n" +
                "{明确的数据分析结论、越详细越好，不要生成多余的注释}";
        return doChat(systemPrompt, userMessage);
    }

    /**
     * AI 对话（兼容旧接口，modelId 参数已废弃）
     *
     * @param modelId 模型ID（已废弃，不再使用）
     * @param message 用户消息
     * @return AI 回复内容
     */
    @Deprecated
    public String doChat(long modelId, String message) {
        return doChat(message);
    }
}
