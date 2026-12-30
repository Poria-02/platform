package cn.poria.common.data.conver.annotation;

import java.lang.annotation.*;

/**
 * 声明内容审核所需的业务标识、目标字段和审核方式。
 *
 * author qiaodi
 * date 2025/9/18 09:03
 * version 6.7.3
 */
@Target({ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface ReviewData {

    /** 待审核内容所属业务记录的标识。 */
    String id();

    /** 待审核的内容。 */
    String value() default "";

    /** 定位业务记录的数据库字段。 */
    String dbKey() default "";

    /** 存放审核内容的数据库字段。 */
    String dbValue() default "";

    /** 审核内容所属服务的标识。 */
    String serviceId() default "";

    /** 业务记录所在的表。 */
    String table() ;

    /** 定位审核记录时附加的筛选条件。 */
    String condition() default "";

    /**
     * 阿里云审核场景，多个场景用逗号分隔，例如 {@code baselineCheck,baselineCheck_pro}。
     *
     * 文本
     * nickname_detection_pro：用户昵称检测_专业版
     * chat_detection_pro：私聊互动内容检测_专业版
     * comment_detection_pro：公聊评论内容检测_专业版
     * ad_compliance_detection_pro：广告法合规检测_专业版
     * ugc_moderation_byllm：UGC场景文本审核大模型服务
     * comment_multilingual_pro_cb：国际业务多语言检测_出海版
     *
     * 图片
     * baselineCheck：通用基线检测
     * baselineCheck_pro：通用基线检测_专业版
     * tonalityImprove：内容治理检测
     * aigcCheck：AIGC图片风险
     * profilePhotoCheck：头像图片检测
     * postImageCheck：帖子评论图片检测
     * advertisingCheck：营销素材检测
     * liveStreamCheck：视频\直播截图检测
     * riskDetection：恶意图片检测
     *
     * 视频
     * videoDetection：视频文件检测
     * videoDetectionByVL：视频文件检测_大模型版
     * videoAigcDetector：AIGC视频生成判定
     */
    String aliYunService() default "";

    /** 审核顺序，push_review 表示先发后审，review_push 表示先审后发。 */
    String reviewMethod() default "";

    /** 机器审核结果的使用方式，1 为绝对值，2 为参考值。 */
    String machineReview() default "";

    /** 操作类型，comment 表示新增评论，modify 表示修改内容。 */
    String type() default "modify";
}