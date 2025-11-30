import express, { Request, Response } from "express";
import bodyParser from "body-parser";
import cors from "cors";
import dotenv from "dotenv";
import nodemailer from "nodemailer";
import { OAuth2Client } from "google-auth-library";
import { GoogleGenerativeAI } from "@google/generative-ai";
import admin from "firebase-admin";
import crypto from "crypto";
import path from "path";
import https from "https";

dotenv.config();
const app = express();
const PORT: number = Number(process.env.PORT) || 3000;

app.use(cors());
6// Increase body parser limit to handle large base64 images/videos
app.use(bodyParser.json({ limit: '200mb' }));
app.use(bodyParser.urlencoded({ limit: '200mb', extended: true }));

// Error handler for payload too large
app.use((err: any, req: express.Request, res: express.Response, next: express.NextFunction) => {
  if (err.type === 'entity.too.large') {
    console.log("❌ Payload too large error:", err.message);
    return res.status(413).json({ 
      success: false, 
      message: "Request payload too large. To fix this: 1) Reduce the number of images/videos attached, 2) Use smaller image sizes, or 3) Compress your media files before uploading. Maximum total size: 200MB." 
    });
  }
  next(err);
});

if (!admin.apps.length) {
  console.log("🔥 Initializing Firebase Admin SDK...");
  admin.initializeApp({
    credential: admin.credential.cert(
      require(path.join(__dirname, "./serviceAccountKey.json"))
    ),
  });
}
const db = admin.firestore();
console.log("✅ Firestore initialized successfully");

const transporter = nodemailer.createTransport({
  service: "gmail",
  auth: {
    user: process.env.EMAIL_USER,
    pass: process.env.EMAIL_PASS,
  },
});

const googleClient = new OAuth2Client(process.env.GOOGLE_CLIENT_ID);

// Initialize Gemini AI
let genAI: GoogleGenerativeAI | null = null;
const geminiApiKey = process.env.GEMINI_API_KEY?.trim();

if (geminiApiKey) {
  try {
    genAI = new GoogleGenerativeAI(geminiApiKey);
    console.log("✅ Gemini AI initialized successfully");
    console.log(`🔑 API Key: ${geminiApiKey.substring(0, 10)}...${geminiApiKey.substring(geminiApiKey.length - 4)}`);
  } catch (error: any) {
    console.error("❌ Failed to initialize Gemini AI:", error.message);
    genAI = null;
  }
} else {
  console.warn("⚠️  Gemini API key not found. AI quiz generation will be disabled.");
  console.warn("💡 Add GEMINI_API_KEY to your .env file to enable AI features.");
}

interface OtpEntry {
  code: string;
  createdAt: number;
  purpose: "register" | "reset";
}
const otpStore: { [email: string]: OtpEntry } = {};

setInterval(() => {
  const now = Date.now();
  const expiryMs = 3 * 60 * 1000;
  let removed = 0;
  for (const email in otpStore) {
    if (now - otpStore[email].createdAt > expiryMs) {
      delete otpStore[email];
      removed++;
    }
  }
  if (removed > 0) console.log(`🧹 Cleaned ${removed} expired OTP(s)`);
}, 60 * 1000);

app.get("/", (req, res) => {
  console.log("📡 GET / - Backend online");
  return res.send("✅ Expressora Backend Running");
});

app.post("/reg-send-otp", async (req: Request, res: Response) => {
  const { email } = req.body;
  if (!email)
    return res.status(400).json({ success: false, message: "Email is required" });

  try {
    const existingUser = await db.collection("users").where("email", "==", email).get();
    if (!existingUser.empty) {
      return res.status(409).json({
        success: false,
        message: "Email already registered. Please log in instead.",
      });
    }

    const otp = Math.floor(10000 + Math.random() * 90000).toString();
    otpStore[email] = { code: otp, createdAt: Date.now(), purpose: "register" };
    console.log(`🔐 [REG] OTP for ${email}: ${otp}`);

    await transporter.sendMail({
        from: `"Expressora" <${process.env.EMAIL_USER}>`,
        to: email,
        subject: "Expressora | Email Verification Code",
        html: `
       <div style="font-family:'Inter',Arial,sans-serif; background-color:#f8fafc; padding:48px 24px; text-align:center;">
         <div style="max-width:720px; margin:auto; background:white; border-radius:20px; padding:44px 40px; box-shadow:0 8px 24px rgba(0,0,0,0.06); border:1px solid #f1f1f1;">
           <img src="https://res.cloudinary.com/dugthtx3b/image/upload/v1761753085/expressora_logo_emnorx.png"
                alt="Expressora Logo"
                width="80"
                style="margin-bottom:20px;">
           <h2 style="color:#111827; font-weight:700; font-size:22px; margin-bottom:8px;">Verify Your Email</h2>
           <p style="color:#374151; font-size:15px; line-height:1.6; margin-bottom:20px;">
             Welcome to <strong>Expressora</strong>!<br>
             Please use the verification code below to confirm your email address.
           </p>

           <div style="display:inline-block; background:linear-gradient(135deg, #FACC15, #FFD84D); color:#111; font-weight:700; font-size:24px; padding:12px 28px; border-radius:10px; letter-spacing:3px; margin:8px 0 10px; box-shadow:0 3px 8px rgba(250,204,21,0.25);">
             ${otp}
           </div>

           <p style="color:#6b7280; font-size:14px; margin-top:8px;">
             This code will expire in <strong>3 minutes</strong>.
           </p>

           <hr style="margin:32px 0; border:none; border-top:1px solid #e5e7eb;">

           <p style="color:#9ca3af; font-size:13px; line-height:1.5;">
             Didn’t request this verification?<br>
             You can safely ignore this email.
           </p>

           <p style="color:#bdbdbd; font-size:12px; margin-top:24px;">
             &copy; ${new Date().getFullYear()} Expressora. All rights reserved.
           </p>
         </div>
       </div>
    `,
      });

    return res.json({ success: true, message: "OTP sent successfully" });
  } catch (error) {
    console.error("❌ /reg-send-otp error:", error);
    return res.status(500).json({ success: false, message: "Failed to send OTP" });
  }
});

app.post("/reg-verify-otp", (req: Request, res: Response) => {
  const { email, otp } = req.body;
  if (!email || !otp)
    return res.status(400).json({ success: false, message: "Email and OTP required" });

  const entry = otpStore[email];
  if (!entry || entry.purpose !== "register")
    return res.status(400).json({ success: false, message: "OTP not found or expired" });

  if (Date.now() - entry.createdAt > 3 * 60 * 1000) {
    delete otpStore[email];
    return res.status(400).json({ success: false, message: "OTP expired" });
  }

  if (entry.code === otp) {
    delete otpStore[email];
    console.log(`✅ [REG] OTP verified for ${email}`);
    return res.json({ success: true, message: "OTP verified successfully" });
  } else {
    return res.status(400).json({ success: false, message: "Invalid OTP" });
  }
});

app.post("/reset-send-otp", async (req: Request, res: Response) => {
  const { email } = req.body;
  if (!email)
    return res.status(400).json({ success: false, message: "Email is required" });

  try {
    const userSnap = await db.collection("users").where("email", "==", email).get();
    if (userSnap.empty) {
      return res.status(404).json({
        success: false,
        message: "Email not found. Please register first.",
      });
    }

    const otp = Math.floor(10000 + Math.random() * 90000).toString();
    otpStore[email] = { code: otp, createdAt: Date.now(), purpose: "reset" };
    console.log(`🔐 [RESET] OTP for ${email}: ${otp}`);

    await transporter.sendMail({
        from: `"Expressora" <${process.env.EMAIL_USER}>`,
        to: email,
        subject: "Expressora | Password Reset Code",
        html: `
        <div style="font-family:'Inter',Arial,sans-serif; background-color:#f8fafc; padding:48px 24px; text-align:center;">
          <div style="max-width:720px; margin:auto; background:white; border-radius:20px; padding:44px 40px; box-shadow:0 8px 24px rgba(0,0,0,0.06); border:1px solid #f1f1f1;">
            <img src="https://res.cloudinary.com/dugthtx3b/image/upload/v1761753085/expressora_logo_emnorx.png"
                 alt="Expressora Logo"
                 width="80"
                 style="margin-bottom:20px;">
            <h2 style="color:#111827; font-weight:700; font-size:22px; margin-bottom:8px;">Reset Your Password</h2>
            <p style="color:#374151; font-size:15px; line-height:1.6; margin-bottom:20px;">
              We received a request to reset your <strong>Expressora</strong> account password.<br>
              Please use the verification code below to continue.
            </p>

            <div style="display:inline-block; background:linear-gradient(135deg, #FACC15, #FFD84D); color:#111; font-weight:700; font-size:24px; padding:12px 28px; border-radius:10px; letter-spacing:3px; margin:8px 0 10px; box-shadow:0 3px 8px rgba(250,204,21,0.25);">
              ${otp}
            </div>

            <p style="color:#6b7280; font-size:14px; margin-top:8px;">
              This code will expire in <strong>3 minutes</strong>.
            </p>

            <hr style="margin:32px 0; border:none; border-top:1px solid #e5e7eb;">

            <p style="color:#9ca3af; font-size:13px; line-height:1.5;">
              Didn’t request a password reset?<br>
              You can safely ignore this email.
            </p>

            <p style="color:#bdbdbd; font-size:12px; margin-top:24px;">
              &copy; ${new Date().getFullYear()} Expressora. All rights reserved.
            </p>
          </div>
        </div>
        `,
      });

    return res.json({ success: true, message: "Reset OTP sent successfully" });
  } catch (error) {
    console.error("❌ /reset-send-otp error:", error);
    return res.status(500).json({ success: false, message: "Failed to send reset OTP" });
  }
});

app.post("/reset-verify-otp", (req: Request, res: Response) => {
  const { email, otp } = req.body;
  if (!email || !otp)
    return res.status(400).json({ success: false, message: "Email and OTP required" });

  const entry = otpStore[email];
  if (!entry || entry.purpose !== "reset")
    return res.status(400).json({ success: false, message: "OTP not found or expired" });

  if (Date.now() - entry.createdAt > 3 * 60 * 1000) {
    delete otpStore[email];
    return res.status(400).json({ success: false, message: "OTP expired" });
  }

  if (entry.code === otp) {
    console.log(`✅ [RESET] OTP verified for ${email}`);
    return res.json({ success: true, message: "OTP verified successfully" });
  } else {
    console.log(`❌ [RESET] Invalid OTP for ${email}`);
    return res.status(400).json({ success: false, message: "Invalid OTP" });
  }
});

app.post("/reset-password", async (req: Request, res: Response) => {
  const { email, newPassword } = req.body;
  if (!email || !newPassword)
    return res.status(400).json({ success: false, message: "Email and password required" });

  try {
    const userSnap = await db.collection("users").where("email", "==", email).get();
    if (userSnap.empty)
      return res.status(404).json({ success: false, message: "User not found" });

    const docId = userSnap.docs[0].id;
    await db.collection("users").doc(docId).update({ 
      password: newPassword,
      updatedAt: admin.firestore.FieldValue.serverTimestamp()
    });

    console.log(`🔑 Password reset for ${email}`);
    return res.json({ success: true, message: "Password reset successful" });
  } catch (error) {
    console.error("❌ /reset-password error:", error);
    return res.status(500).json({ success: false, message: "Failed to reset password" });
  }
});

app.post("/google-auth", async (req: Request, res: Response) => {
  const { token } = req.body;
  if (!token)
    return res.status(400).json({ success: false, message: "Token required" });

  try {
    const ticket = await googleClient.verifyIdToken({
      idToken: token,
      audience: process.env.GOOGLE_CLIENT_ID,
    });
    const payload = ticket.getPayload();
    if (!payload) throw new Error("Invalid Google token");

    const { email, name, picture } = payload;
    console.log(`✅ Google verified user: ${email}`);
    return res.status(200).json({ success: true, user: { email, name, picture } });
  } catch (error: any) {
    console.error("❌ Google auth failed:", error.message);
    return res.status(401).json({ success: false, message: error.message });
  }
});

// AI-powered quiz question generation endpoint
app.post("/generate-quiz-questions", async (req: Request, res: Response) => {
  const { difficulty, count = 5 } = req.body;

  if (!difficulty) {
    return res.status(400).json({ 
      success: false, 
      message: "Difficulty level is required" 
    });
  }

  if (!genAI) {
    return res.status(503).json({ 
      success: false, 
      message: "AI service is not available. Please set GEMINI_API_KEY in .env file and restart the server." 
    });
  }

  try {
    // Get available model (tries different models until one works)
    // If all models fail, catch error and return helpful message
    let model: any;
    let modelName: string;
    try {
      const modelResult = await getAvailableModel();
      model = modelResult.model;
      modelName = modelResult.modelName;
      console.log(`🤖 Using model: ${modelName} for quiz generation`);
    } catch (modelError: any) {
      // If no models are available (quota exceeded or all models failed)
      console.error(`❌ No AI models available for quiz generation: ${modelError.message}`);
      const quotaStatus = getQuotaStatus();
      const resetTime = quotaStatus.willResetAt.toLocaleString("en-US", { timeZone: "Asia/Manila" });
      
      return res.status(503).json({
        success: false,
        message: `AI service is temporarily unavailable. ${isQuotaError(modelError) 
          ? `API quota exceeded (${quotaStatus.count}/${quotaStatus.limit}). Please try again after ${resetTime} (${quotaStatus.hoursUntilReset} hour(s) from now).`
          : `All AI models are currently unavailable. Please try again in a few moments.`}`,
        quotaExceeded: isQuotaError(modelError),
        resetTime: isQuotaError(modelError) ? resetTime : undefined,
        hoursUntilReset: isQuotaError(modelError) ? quotaStatus.hoursUntilReset : undefined
      });
    }

    const difficultyDescriptions: { [key: string]: string } = {
      EASY: "Beginner level - Simple, common sign language vocabulary and basic phrases. Questions should be straightforward with clear visual signs. Use simple one-word answers like: Yes, No, Love, Home, Good, Bad, Food, Water, Hello, Thanks, Please, Sorry, Happy, Angry, ASL, FSL, Morning, Evening, Night, Today, Tomorrow, Yesterday (all 10 chars or less).",
      MEDIUM: "Intermediate level - More complex signs, phrases, and common expressions. Questions require understanding of context. Use one-word answers like: Family, Friend, School, Work, Help, Stop, Wait, Come, Go, Stay, Sleep, Eat, Drink, Think, Feel, Know, See, Hear, Want, Need, Person, People, Child, Woman, Man, Woman, Brother, Sister, Mother, Father (all 10 chars or less).",
      DIFFICULT: "Advanced level - Complex signs, idioms, and nuanced expressions. Questions require deeper understanding and interpretation. Use one-word answers like: Learn, Teach, Study, Write, Read, Speak, Sign, Quiet, Loud, Fast, Slow, Easy, Hard, Right, Wrong, True, False, Here, There, Where, When, What, Who, Why, How, Understand, Remember, Forget, Believe, Accept, Reject (all 10 chars or less).",
      PRO: "Expert level - Master-level signs, technical vocabulary, and sophisticated expressions. Questions are challenging and require expertise. Use one-word answers like: Expert, Master, Skill, Talent, Gift, Power, Force, Energy, Light, Dark, Bright, Clear, Sharp, Smart, Wise, Brave, Calm, Peace, Hope, Faith, Trust, Honor, Pride, Dream, Goal, Wisdom, Courage, Respect, Dignity, Freedom (all 10 chars or less)."
    };

    const difficultyDesc = difficultyDescriptions[difficulty.toUpperCase()] || difficultyDescriptions.EASY;
    const numQuestions = Math.min(Math.max(parseInt(count) || 5, 1), 10); // Between 1-10 questions

    const prompt = `You are an AI assistant helping to create quiz questions for Expressora: An AI-Powered Mobile Application for American and Filipino Sign Language.

Generate exactly ${numQuestions} multiple-choice quiz questions for ${difficulty} difficulty level.

IMPORTANT: These questions are for a quiz where users will see SIGN LANGUAGE IMAGES (pictures of hand signs) and need to identify what the sign means or what sign language it is.

Guidelines:
- ${difficultyDesc}
- Each question should be about IDENTIFYING SIGN LANGUAGE from images
- Questions should test knowledge of sign vocabulary meanings, sign identification, or differences between ASL and FSL signs
- Questions should be phrased as if the user is LOOKING AT A SIGN LANGUAGE IMAGE and needs to identify it
- Question format examples:
  * "What does this sign mean? (showing a sign image)"
  * "What sign language is this sign from? (ASL or FSL)"
  * "Which word/phrase does this sign represent?"
  * "What is the meaning of this ASL/FSL sign?"
- Questions can cover: sign vocabulary (words/phrases like "thank you", "hello", "goodbye", "yes", "no", "please", "sorry", "love", "family", etc.), sign meanings, common ASL/FSL expressions, basic sign language concepts, differences between ASL and FSL signs
- Focus on common, everyday signs that users would recognize and learn
- Format: Each question should have a question text, one correct answer, and 3 wrong options (distractors)
- Keep question text under 500 characters
- ABSOLUTELY CRITICAL FOR ALL DIFFICULTY LEVELS (EASY, MEDIUM, DIFFICULT, PRO): Answer choices MUST be EXACTLY ONE WORD ONLY with MAXIMUM 10 CHARACTERS - NO EXCEPTIONS, NO SPACES, NO HYPHENS, NO MULTIPLE WORDS. The design uses boxes (50% screen width, 56dp height) in a 2-column grid layout. If text exceeds 10 characters, users CANNOT READ IT because there is NO ellipsis or scrolling - the text will be CUT OFF and unreadable.
- THIS RULE APPLIES TO ALL DIFFICULTY LEVELS: Even for PRO difficulty with complex signs, you MUST use one-word answers that are 10 characters or less. For example: "Thank you" → "Thanks" (6), "Goodbye" → "Bye" (3), "I love you" → "Love" (4), "Good morning" → "Morning" (7) or "Hello" (5)
- STRICT EXAMPLES by difficulty level (all 10 chars or less):
  * EASY: "Yes" (3), "No" (2), "Love" (4), "Home" (4), "Good" (4), "Bad" (3), "Food" (4), "Water" (5), "Hello" (5), "Thanks" (6), "Please" (6), "Sorry" (5), "Happy" (5), "Morning" (7), "Evening" (7), "Tomorrow" (8), "Yesterday" (9), "ASL" (3), "FSL" (3)
  * MEDIUM: "Family" (6), "Friend" (6), "School" (6), "Work" (4), "Help" (4), "Stop" (4), "Wait" (4), "Person" (6), "People" (6), "Brother" (7), "Sister" (6), "Mother" (6), "Father" (6), "Child" (5), "Woman" (5), "Man" (3)
  * DIFFICULT: "Learn" (5), "Teach" (5), "Study" (5), "Write" (5), "Read" (4), "Speak" (5), "Sign" (4), "Quiet" (5), "Understand" (10), "Remember" (8), "Forget" (6), "Believe" (7), "Accept" (6), "Reject" (6)
  * PRO: "Expert" (6), "Master" (6), "Skill" (5), "Talent" (6), "Power" (5), "Energy" (6), "Wisdom" (6), "Courage" (7), "Respect" (7), "Dignity" (7), "Freedom" (7), "Liberty" (7)
- NEVER use phrases or multi-word answers. If a sign represents multiple words, choose the MOST IMPORTANT SINGLE WORD. 
- IMPORTANT: Use the ORIGINAL word if it fits within 10 characters. For example: "Morning" (7 chars) → keep "Morning", "Understand" (10 chars) → keep "Understand", "Tomorrow" (8 chars) → keep "Tomorrow". Only use shortcuts/alternatives if the word exceeds 10 characters.
- Examples of when to shortcut: "Goodbye" (7 chars but common to use "Bye" 3 chars), "Thank you" (phrase) → "Thanks" (6 chars). But "Morning" (7 chars) should stay as "Morning", not "Hello".
- Before returning JSON, manually count EVERY character in EVERY choice to ensure it's exactly 10 or fewer characters.
- IF YOU CANNOT FIND A ONE-WORD ANSWER THAT IS 10 CHARACTERS OR LESS, choose a different sign/question that allows for a shorter answer.
- Wrong options should be plausible but clearly incorrect
- Wrong options should not be duplicates of each other or the correct answer
- Make questions relevant to the Expressora app context - a mobile application for learning both ASL and FSL through visual sign identification

Return ONLY a valid JSON array with this exact structure:
[
  {
    "question": "Question text here (phrased as if user is looking at a sign image)",
    "correctAnswer": "Hello",
    "wrongOptions": ["Thanks", "Yes", "Love"]
  },
  ...
]

FINAL CRITICAL REMINDER: ALL answer choices (correctAnswer and wrongOptions) for ALL difficulty levels (EASY, MEDIUM, DIFFICULT, PRO) MUST be EXACTLY ONE WORD ONLY with MAXIMUM 10 CHARACTERS. NO PHRASES, NO MULTIPLE WORDS, NO SPACES, NO HYPHENS. Users CANNOT read choices that exceed 10 characters - there is no ellipsis, no scrolling, text will be cut off. 

Examples of required transformations:
- "Thank you" → "Thanks" (6 chars)
- "Goodbye" → "Bye" (3 chars)  
- "I love you" → "Love" (4 chars)
- "Good morning" → "Morning" (7 chars) - NOW ALLOWED with 10 char limit
- "See you later" → "Later" (5 chars) or "Bye" (3 chars)
- "How are you" → "How" (3 chars) or "Fine" (4 chars)
- "I understand" → "Understand" (10 chars) - NOW ALLOWED

Before returning JSON, count every character in every choice. If any choice is longer than 10 characters or contains spaces, you MUST replace it with a shorter one-word alternative. This applies to EASY, MEDIUM, DIFFICULT, and PRO difficulty levels equally.

Make sure the JSON is valid and can be parsed. Do not include any explanation or markdown formatting, just the JSON array.`;

    console.log(`🤖 Generating ${numQuestions} quiz questions for ${difficulty} difficulty...`);

    // Use retry logic for API calls with automatic fallback to other models
    let result: any = null;
    let response: any = null;
    let text: string = "";
    let currentModel = model;
    let currentModelName = modelName;
    
    try {
      const maxRetries = shouldUseConservativeMode() ? 1 : 2;
      const baseDelay = shouldUseConservativeMode() ? 3000 : 2000;
      
      result = await retryWithBackoff(async () => {
        return await currentModel.generateContent(prompt);
      }, maxRetries, baseDelay);
      
      response = await result.response;
      text = response.text();
    } catch (error: any) {
      // If model fails, automatically try fallback models
      console.log(`⚠️  Model ${currentModelName} failed. Automatically trying other models...`);
      
      try {
        // Get fallback model (excludes the failed one)
        const fallback = await getAvailableModelWithFallback(currentModelName);
        currentModel = fallback.model;
        currentModelName = fallback.modelName;
        
        console.log(`🔄 Switched to fallback model: ${currentModelName}`);
        
        // Retry with fallback model
        const maxRetries = shouldUseConservativeMode() ? 1 : 2;
        const baseDelay = shouldUseConservativeMode() ? 3000 : 2000;
        
        result = await retryWithBackoff(async () => {
          return await currentModel.generateContent(prompt);
        }, maxRetries, baseDelay);
        
        response = await result.response;
        text = response.text();
        console.log(`✅ Fallback model ${currentModelName} succeeded`);
      } catch (fallbackError: any) {
        // If all models fail, return proper error response
        console.error(`❌ All fallback models failed: ${fallbackError.message}`);
        const quotaStatus = getQuotaStatus();
        const resetTime = quotaStatus.willResetAt.toLocaleString("en-US", { timeZone: "Asia/Manila" });
        
        return res.status(503).json({
          success: false,
          message: `AI service is temporarily unavailable. ${isQuotaError(fallbackError) 
            ? `API quota exceeded (${quotaStatus.count}/${quotaStatus.limit}). Please try again after ${resetTime} (${quotaStatus.hoursUntilReset} hour(s) from now).`
            : `All AI models are currently unavailable. Please try again in a few moments or reduce the number of questions (currently ${numQuestions}).`}`,
          quotaExceeded: isQuotaError(fallbackError),
          resetTime: isQuotaError(fallbackError) ? resetTime : undefined,
          hoursUntilReset: isQuotaError(fallbackError) ? quotaStatus.hoursUntilReset : undefined
        });
      }
    }

    // Extract JSON from response (remove markdown code blocks if present)
    let jsonText = text.trim();
    if (jsonText.startsWith("```json")) {
      jsonText = jsonText.replace(/```json\n?/g, "").replace(/```\n?/g, "");
    } else if (jsonText.startsWith("```")) {
      jsonText = jsonText.replace(/```\n?/g, "");
    }

    // Parse the JSON
    const questions = JSON.parse(jsonText);

    if (!Array.isArray(questions) || questions.length === 0) {
      throw new Error("Invalid response format from AI");
    }

    // Helper function to validate and fix choices (one word, max 10 characters)
    // IMPORTANT: Preserve original word if it fits (10 chars or less), only shortcut if it exceeds 10
    const validateAndFixChoice = (choice: string, fallbackOptions: string[] = ["Yes", "No", "Love", "Home", "Good"]): string => {
      if (!choice) return fallbackOptions[0]; // Default fallback
      
      let cleaned = choice.trim();
      
      // Remove any spaces, hyphens, and take only the first word
      const firstWord = cleaned.split(/[\s\-]+/)[0];
      
      // If the word is 10 characters or less and is a single word, keep it as is
      if (firstWord.length <= 10 && !firstWord.includes(" ")) {
        return firstWord;
      }
      
      // Only if it exceeds 10 characters, try to find a shorter alternative
      if (firstWord.length > 10) {
        // Try to find a shorter synonym or use fallback
        // Only apply shortcuts for words that are too long
        const alternatives: { [key: string]: string } = {
          "Goodbye": "Bye",
          "Welcome": "Hello",
          "Afternoon": "Noon",
        };
        
        const lowerFirst = firstWord.toLowerCase();
        if (alternatives[firstWord]) {
          cleaned = alternatives[firstWord];
        } else if (lowerFirst.startsWith("goodbye")) {
          cleaned = "Bye";
        } else {
          // Last resort: truncate only if no alternative found
          cleaned = firstWord.substring(0, 10);
          console.warn(`⚠️ Choice "${choice}" was too long (${firstWord.length} chars) and truncated to "${cleaned}". AI should have generated a shorter word.`);
        }
      } else {
        // If it's 10 or less but has spaces, just take first word
        cleaned = firstWord;
      }
      
      // Ensure it's not empty
      if (cleaned.length === 0) {
        cleaned = fallbackOptions[0];
      }
      
      // Final check - should never exceed 10, but double-check
      if (cleaned.length > 10) {
        cleaned = cleaned.substring(0, 10);
        console.warn(`⚠️ Choice "${choice}" still exceeded 10 chars after processing. Final: "${cleaned}"`);
      }
      
      return cleaned;
    };

    // Validate each question has required fields and fix choices
    const validQuestions = questions
      .filter((q: any) =>
        q.question &&
        q.correctAnswer &&
        Array.isArray(q.wrongOptions) &&
        q.wrongOptions.length >= 1 &&
        q.wrongOptions.length <= 3
      )
      .map((q: any) => ({
        question: q.question.trim(),
        correctAnswer: validateAndFixChoice(q.correctAnswer),
        wrongOptions: q.wrongOptions
          .map((opt: string) => validateAndFixChoice(opt))
          .slice(0, 3)
          .filter((opt: string, index: number, arr: string[]) => 
            // Remove duplicates and ensure not same as correct answer
            opt !== validateAndFixChoice(q.correctAnswer) && 
            arr.indexOf(opt) === index
          )
      }))
      .filter((q: any) => 
        // Ensure we still have at least 1 wrong option after filtering
        q.wrongOptions.length >= 1
      );

    if (validQuestions.length === 0) {
      throw new Error("No valid questions generated");
    }

    console.log(`✅ Successfully generated ${validQuestions.length} quiz questions`);

    return res.json({
      success: true,
      questions: validQuestions
    });

  } catch (error: any) {
    console.error("❌ Error generating quiz questions:", error.message);
    console.error("Full error:", error);
    
    // Provide more helpful error messages
    let errorMessage = "Failed to generate quiz questions";
    if (error.message?.includes("API key not valid") || error.message?.includes("API_KEY_INVALID")) {
      errorMessage = "Invalid API key. Please check your GEMINI_API_KEY in .env file and make sure it's valid. Get a new key from https://aistudio.google.com/apikey";
    } else if (error.message?.includes("quota") || error.message?.includes("rate limit")) {
      errorMessage = "API quota exceeded. Please try again later or check your API usage limits.";
    } else if (error.message?.includes("network") || error.message?.includes("timeout")) {
      errorMessage = "Network error. Please check your internet connection and try again.";
    } else {
      errorMessage = `Failed to generate quiz questions: ${error.message}`;
    }
    
    return res.status(500).json({
      success: false,
      message: errorMessage
    });
  }
});

// AI-powered lesson generation endpoint
app.post("/generate-lesson", async (req: Request, res: Response) => {
  const { topic, count = 1 } = req.body;

  if (!topic || topic.trim().length === 0) {
    return res.status(400).json({ 
      success: false, 
      message: "Topic is required" 
    });
  }

  if (!genAI) {
    return res.status(503).json({ 
      success: false, 
      message: "AI service is not available. Please set GEMINI_API_KEY in .env file." 
    });
  }

  try {
    // Get available model (tries different models until one works)
    // If all models fail, catch error and return helpful message
    let model: any;
    let modelName: string;
    try {
      const modelResult = await getAvailableModel();
      model = modelResult.model;
      modelName = modelResult.modelName;
      console.log(`🤖 Using model: ${modelName} for lesson generation`);
    } catch (modelError: any) {
      // If no models are available (quota exceeded or all models failed)
      console.error(`❌ No AI models available for lesson generation: ${modelError.message}`);
      const quotaStatus = getQuotaStatus();
      const resetTime = quotaStatus.willResetAt.toLocaleString("en-US", { timeZone: "Asia/Manila" });
      
      return res.status(503).json({
        success: false,
        message: `AI service is temporarily unavailable. ${isQuotaError(modelError) 
          ? `API quota exceeded (${quotaStatus.count}/${quotaStatus.limit}). Please try again after ${resetTime} (${quotaStatus.hoursUntilReset} hour(s) from now).`
          : `All AI models are currently unavailable. Please try again in a few moments.`}`,
        quotaExceeded: isQuotaError(modelError),
        resetTime: isQuotaError(modelError) ? resetTime : undefined,
        hoursUntilReset: isQuotaError(modelError) ? quotaStatus.hoursUntilReset : undefined
      });
    }
    const numLessons = Math.min(Math.max(parseInt(count) || 1, 1), 5); // Between 1-5 lessons

    const prompt = `You are an AI assistant helping to create learning lessons for Expressora: An AI-Powered Mobile Application for American and Filipino Sign Language.

IMPORTANT: ALL lessons MUST be exclusively about American Sign Language (ASL) and/or Filipino Sign Language (FSL/FilSL). Do NOT generate content about spoken languages, general communication, or other topics unrelated to sign language.

CRITICAL: You MUST generate EXACTLY ${numLessons} comprehensive learning lesson(s) about "${topic}" that is STRICTLY related to American Sign Language (ASL) and/or Filipino Sign Language (FSL/FilSL). Do NOT generate fewer than ${numLessons} lessons. The JSON array MUST contain exactly ${numLessons} lesson objects.

Guidelines:
- MANDATORY: Every lesson MUST focus on ASL and/or FSL sign language learning
- Lessons should cover: ASL/FSL sign vocabulary, sign meanings, sign phrases, sign grammar, cultural context in deaf communities, differences between ASL and FSL, common ASL/FSL expressions, sign language structure, finger spelling, or sign language conversation
- Topics can include: Basic ASL/FSL greetings, ASL/FSL numbers, ASL/FSL alphabet, ASL vs FSL differences, ASL/FSL family signs, ASL/FSL emotions, ASL/FSL daily conversation, ASL/FSL grammar rules, etc.
- Make lessons relevant to the Expressora app context - a mobile application specifically for learning both ASL and FSL
- Keep lesson titles to maximum 100 characters (spaces allowed), and clearly indicate if it's about ASL, FSL, or both
- Keep lesson content under 5000 characters (comprehensive but concise)
- tryItems: ONE WORD ONLY, MAX 6 CHARACTERS, NO SPACES. Select 3-5 words from this list:
  * Greetings/Manners: "Hello" (5), "Thanks" (6), "Please" (6), "Sorry" (5), "Bye" (3), "Good" (4), "Nice" (4), "Hi" (2)
  * Family: "Family" (6), "Mother" (6), "Father" (6), "Sister" (6), "Child" (5), "Parent" (6), "Baby" (4), "Son" (3)
  * Emotions: "Happy" (5), "Sad" (3), "Angry" (5), "Love" (4), "Calm" (4), "Brave" (5), "Peace" (5), "Hope" (4), "Joy" (3), "Fear" (4)
  * Daily Activities: "Eat" (3), "Drink" (5), "Sleep" (5), "Work" (4), "Home" (4), "School" (6), "Study" (5), "Play" (4), "Read" (4), "Write" (5)
  * Actions: "Learn" (5), "Teach" (5), "Help" (4), "Stop" (4), "Wait" (4), "Come" (4), "Go" (2), "Stay" (4), "Run" (3), "Walk" (4)
  * Time: "Today" (5), "Now" (3), "Later" (5), "Soon" (4), "Early" (5), "Late" (4), "Night" (5), "Day" (3)
  * Common: "Yes" (3), "No" (2), "Water" (5), "Food" (4), "Friend" (6), "Person" (6), "People" (6), "Man" (3), "Woman" (5), "ASL" (3), "FSL" (3)
- Select 3-5 words from the appropriate category based on lesson topic. DO NOT create new words - only use words from the list above.

Return ONLY a valid JSON array with this exact structure:
[
  {
    "title": "Lesson Title Here (must be about ASL/FSL, max 100 chars, spaces allowed)",
    "content": "Comprehensive lesson content explaining the topic in detail. Include explanations, examples, and educational information about ASL/FSL sign language related to the topic. MUST be about sign language learning.",
    "tryItems": ["Hello", "Thanks", "Please", "Sorry", "Hi"]
  },
  ...
]

FINAL CRITICAL REMINDER: tryItems MUST be ONE WORD ONLY, MAX 6 CHARACTERS, NO SPACES. Select 3-5 words from the list above based on lesson topic. DO NOT create new words.

Make sure the JSON is valid and can be parsed. Do not include any explanation or markdown formatting, just the JSON array.`;

    console.log(`🤖 Generating ${numLessons} lesson(s) about "${topic}"...`);

    // Use retry logic for API calls with automatic fallback to other models
    let result: any = null;
    let response: any = null;
    let text: string = "";
    let currentModel = model;
    let currentModelName = modelName;
    
    try {
      result = await retryWithBackoff(async () => {
        return await currentModel.generateContent(prompt);
      }, 3, 2000);
      
      response = await result.response;
      text = response.text();
    } catch (error: any) {
      // If model fails (quota error or other error), automatically try fallback models
      console.log(`⚠️  Model ${currentModelName} failed. Automatically trying other models...`);
      
      try {
        // Get fallback model (excludes the failed one)
        const fallback = await getAvailableModelWithFallback(currentModelName);
        currentModel = fallback.model;
        currentModelName = fallback.modelName;
        
        console.log(`🔄 Switched to fallback model: ${currentModelName}`);
        
        // Retry with fallback model
        result = await retryWithBackoff(async () => {
          return await currentModel.generateContent(prompt);
        }, 2, 3000);
        
        response = await result.response;
        text = response.text();
        console.log(`✅ Fallback model ${currentModelName} succeeded`);
      } catch (fallbackError: any) {
        // If all models fail, return proper error response
        console.error(`❌ All fallback models failed: ${fallbackError.message}`);
        const quotaStatus = getQuotaStatus();
        const resetTime = quotaStatus.willResetAt.toLocaleString("en-US", { timeZone: "Asia/Manila" });
        
        return res.status(503).json({
          success: false,
          message: `AI service is temporarily unavailable. ${isQuotaError(fallbackError) 
            ? `API quota exceeded (${quotaStatus.count}/${quotaStatus.limit}). Please try again after ${resetTime} (${quotaStatus.hoursUntilReset} hour(s) from now).`
            : `All AI models are currently unavailable. Please try again in a few moments or reduce the number of lessons (currently ${numLessons}).`}`,
          quotaExceeded: isQuotaError(fallbackError),
          resetTime: isQuotaError(fallbackError) ? resetTime : undefined,
          hoursUntilReset: isQuotaError(fallbackError) ? quotaStatus.hoursUntilReset : undefined
        });
      }
    }

    // Extract JSON from response (remove markdown code blocks if present)
    let jsonText = text.trim();
    if (jsonText.startsWith("```json")) {
      jsonText = jsonText.replace(/```json\n?/g, "").replace(/```\n?/g, "");
    } else if (jsonText.startsWith("```")) {
      jsonText = jsonText.replace(/```\n?/g, "");
    }

    // Parse the JSON
    const lessons = JSON.parse(jsonText);

    if (!Array.isArray(lessons) || lessons.length === 0) {
      throw new Error("Invalid response format from AI");
    }

    console.log(`📊 AI generated ${lessons.length} lesson(s), requested ${numLessons}`);
    
    // Warn if AI generated fewer lessons than requested
    if (lessons.length < numLessons) {
      console.warn(`⚠️  AI only generated ${lessons.length} lesson(s) but ${numLessons} were requested`);
    }

    // Helper function to get relevant words based on lesson topic
    const getRelevantWords = (topic: string, title: string): string[] => {
      const topicLower = (topic + " " + title).toLowerCase();
      
      // Greetings/Manners category
      if (topicLower.includes("greet") || topicLower.includes("hello") || topicLower.includes("hi") || 
          topicLower.includes("thanks") || topicLower.includes("please") || topicLower.includes("sorry")) {
        return ["Hello", "Thanks", "Please", "Sorry", "Bye", "Good", "Nice", "Hi"];
      }
      
      // Family category
      if (topicLower.includes("family") || topicLower.includes("mother") || topicLower.includes("father") ||
          topicLower.includes("parent") || topicLower.includes("sister") || topicLower.includes("brother") ||
          topicLower.includes("child") || topicLower.includes("baby")) {
        return ["Family", "Mother", "Father", "Sister", "Child", "Parent", "Baby", "Son"];
      }
      
      // Emotions category
      if (topicLower.includes("emotion") || topicLower.includes("feel") || topicLower.includes("happy") ||
          topicLower.includes("sad") || topicLower.includes("angry") || topicLower.includes("love") ||
          topicLower.includes("calm") || topicLower.includes("brave")) {
        return ["Happy", "Sad", "Angry", "Love", "Calm", "Brave", "Peace", "Hope", "Joy", "Fear"];
      }
      
      // Daily Activities category
      if (topicLower.includes("daily") || topicLower.includes("activity") || topicLower.includes("eat") ||
          topicLower.includes("drink") || topicLower.includes("sleep") || topicLower.includes("work") ||
          topicLower.includes("home") || topicLower.includes("school") || topicLower.includes("study")) {
        return ["Eat", "Drink", "Sleep", "Work", "Home", "School", "Study", "Play", "Read", "Write"];
      }
      
      // Actions category
      if (topicLower.includes("action") || topicLower.includes("learn") || topicLower.includes("teach") ||
          topicLower.includes("help") || topicLower.includes("stop") || topicLower.includes("wait") ||
          topicLower.includes("come") || topicLower.includes("go")) {
        return ["Learn", "Teach", "Help", "Stop", "Wait", "Come", "Go", "Stay", "Run", "Walk"];
      }
      
      // Time category
      if (topicLower.includes("time") || topicLower.includes("today") || topicLower.includes("tomorrow") ||
          topicLower.includes("yesterday") || topicLower.includes("now") || topicLower.includes("later") ||
          topicLower.includes("night") || topicLower.includes("day")) {
        return ["Today", "Now", "Later", "Soon", "Early", "Late", "Night", "Day"];
      }
      
      // Default: Common/Greetings (most versatile)
      return ["Hello", "Thanks", "Please", "Sorry", "Hi", "Good", "Nice", "Yes", "No"];
    };

    // Helper function to validate and fix tryItems (one word, max 6 characters)
    const validateAndFixTryItem = (item: string, relevantWords: string[]): string => {
      if (!item) return relevantWords[0] || "Hello";
      
      let cleaned = item.trim();
      
      // Remove quotes, punctuation, and extra whitespace
      cleaned = cleaned.replace(/['"]/g, '').replace(/[^\w\s]/g, ' ').trim();
      
      // Extract first word only (handle sentences)
      const words = cleaned.split(/[\s\-]+/);
      const firstWord = words[0] || "";
      
      // If empty, use fallback from relevant words
      if (!firstWord || firstWord.length === 0) {
        return relevantWords[0] || "Hello";
      }
      
      // Approved list of words (max 6 chars)
      const approvedWords = [
        "Hello", "Thanks", "Please", "Sorry", "Bye", "Good", "Nice", "Hi",
        "Family", "Mother", "Father", "Sister", "Child", "Parent", "Baby", "Son",
        "Happy", "Sad", "Angry", "Love", "Calm", "Brave", "Peace", "Hope", "Joy", "Fear",
        "Eat", "Drink", "Sleep", "Work", "Home", "School", "Study", "Play", "Read", "Write",
        "Learn", "Teach", "Help", "Stop", "Wait", "Come", "Go", "Stay", "Run", "Walk",
        "Today", "Now", "Later", "Soon", "Early", "Late", "Night", "Day",
        "Yes", "No", "Water", "Food", "Friend", "Person", "People", "Man", "Woman", "ASL", "FSL"
      ];
      
      // Check if first word matches any approved word (case-insensitive)
      const matchedWord = approvedWords.find(w => w.toLowerCase() === firstWord.toLowerCase());
      if (matchedWord && matchedWord.length <= 6) {
        return matchedWord;
      }
      
      // Try to find shorter alternative for common AI mistakes (use relevant words from topic)
      const getRelevantAlternative = (word: string): string | null => {
        const lowerWord = word.toLowerCase();
        // Check if word starts with common patterns and map to relevant category
        if (lowerWord.startsWith("thank")) {
          return relevantWords.find(w => w.toLowerCase().includes("thank") || w === "Thanks") || relevantWords[0];
        } else if (lowerWord.startsWith("goodbye") || lowerWord.startsWith("bye")) {
          return relevantWords.find(w => w === "Bye" || w.toLowerCase().includes("bye")) || relevantWords[0];
        } else if (lowerWord.startsWith("good") || lowerWord.startsWith("nice")) {
          return relevantWords.find(w => w === "Good" || w === "Nice") || relevantWords[0];
        } else if (lowerWord.startsWith("practice") || lowerWord.startsWith("signing") || 
                   lowerWord.startsWith("engage") || lowerWord.startsWith("think") || 
                   lowerWord.startsWith("review") || lowerWord.startsWith("focus")) {
          // For practice/signing words, use first relevant word from topic
          return relevantWords[0];
        }
        return null;
      };
      
      const lowerFirst = firstWord.toLowerCase();
      const alternative = getRelevantAlternative(firstWord);
      if (alternative) {
        return alternative;
      }
      
      // If word is 6 chars or less and looks valid, check if it's close to an approved word
      if (firstWord.length <= 6) {
        // Check for partial matches in approved list
        const partialMatch = approvedWords.find(w => 
          w.toLowerCase().includes(lowerFirst) || lowerFirst.includes(w.toLowerCase())
        );
        if (partialMatch && partialMatch.length <= 6) {
          return partialMatch;
        }
        // If no match found, use relevant word from topic category
        const relevantMatch = relevantWords.find(w => w.length <= 6);
        if (relevantMatch) {
          console.warn(`⚠️ TryItem "${item}" (${firstWord}) is not in approved list. Using relevant word: "${relevantMatch}"`);
          return relevantMatch;
        }
        // Last resort: use first relevant word
        return relevantWords[0] || "Hello";
      }
      
      // If word is longer than 6 chars, use relevant word from topic (NO TRUNCATION)
      const relevantMatch = relevantWords.find(w => w.length <= 6);
      if (relevantMatch) {
        console.warn(`⚠️ TryItem "${item}" (${firstWord}, ${firstWord.length} chars) is too long. Using relevant word: "${relevantMatch}"`);
        return relevantMatch;
      }
      return relevantWords[0] || "Hello";
    };

    // Validate each lesson has required fields and fix tryItems
    const validLessons = lessons.map((l: any) => {
      // Get relevant words based on lesson topic and title
      const relevantWords = getRelevantWords(topic, l.title || "");
      
      // Fix tryItems before validation (pass relevant words for context-aware fallbacks)
      if (Array.isArray(l.tryItems)) {
        l.tryItems = l.tryItems
          .map((item: string) => validateAndFixTryItem(item, relevantWords))
          .filter((item: string) => item.length > 0) // Remove empty items
          .slice(0, 5); // Limit to 5
      }
      
      return l;
    }).filter((l: any) => {
      const titleTrimmed = l.title?.trim() || "";
      const hasValidTitle = l.title && 
        titleTrimmed.length > 0 &&
        titleTrimmed.length <= 100; // Max 100 characters, spaces allowed
      
      // Validate try items: one word, max 6 chars, no spaces (after fixing)
      const hasValidTryItems = Array.isArray(l.tryItems) && 
        l.tryItems.length >= 3 &&
        l.tryItems.length <= 5 &&
        l.tryItems.every((item: string) => {
          const itemTrimmed = item?.trim() || "";
          return itemTrimmed.length > 0 &&
            itemTrimmed.length <= 6 &&
            !itemTrimmed.includes(" "); // One word only, no spaces
        });
      
      return hasValidTitle &&
        l.content && 
        l.content.trim().length > 0 &&
        l.content.trim().length <= 5000 &&
        hasValidTryItems;
    });

    if (validLessons.length === 0) {
      throw new Error("No valid lessons generated");
    }

    console.log(`✅ Successfully validated ${validLessons.length} lesson(s) out of ${lessons.length} generated (requested: ${numLessons})`);

    return res.json({
      success: true,
      lessons: validLessons.map((l: any) => {
        const titleTrimmed = l.title.trim();
        // Ensure title is max 100 chars (additional validation)
        const finalTitle = titleTrimmed.substring(0, 100);
        // Try items are already validated and fixed above, just ensure they meet final criteria
        const finalTryItems = (l.tryItems || [])
          .filter((item: string) => item && item.length > 0 && item.length <= 6 && !item.includes(" "))
          .slice(0, 5);
        return {
          title: finalTitle,
          content: l.content.trim(),
          tryItems: finalTryItems
        };
      })
    });

  } catch (error: any) {
    console.error("❌ Error generating lesson:", error.message);
    
    // Provide more helpful error messages
    let errorMessage = "Failed to generate lesson";
    if (error.message?.includes("overloaded") || error.message?.includes("503") || error.message?.includes("Service Unavailable")) {
      errorMessage = `Model is currently overloaded. Please try again in a few moments or reduce the number of lessons (currently ${count}). The AI service is experiencing high traffic.`;
    } else if (error.message?.includes("API key not valid") || error.message?.includes("API_KEY_INVALID")) {
      errorMessage = "Invalid API key. Please check your GEMINI_API_KEY in .env file and make sure it's valid. Get a new key from https://aistudio.google.com/apikey";
    } else if (error.message?.includes("quota") || error.message?.includes("rate limit")) {
      errorMessage = "API quota exceeded. Please try again later or check your API usage limits.";
    } else if (error.message?.includes("network") || error.message?.includes("timeout")) {
      errorMessage = "Network error. Please check your internet connection and try again.";
    } else {
      errorMessage = `Failed to generate lesson: ${error.message}`;
    }
    
    return res.status(500).json({
      success: false,
      message: errorMessage
    });
  }
});

// Helper function to get next difficulty level
function getNextDifficulty(current: string): string | null {
  const difficultyOrder: { [key: string]: string } = {
    "Easy": "Medium",
    "Medium": "Difficult", 
    "Difficult": "Pro",
    "EASY": "Medium",
    "MEDIUM": "Difficult",
    "DIFFICULT": "Pro",
    "PRO": null as any
  };
  return difficultyOrder[current] || null;
}

// Fallback assessment analysis function (works without AI)
function generateFallbackAssessment(data: {
  totalAttempts: number;
  overallAverage: number;
  bestScore: number;
  lessonsViewed: number;
  lessonsCompleted: number;
  activeDays: number;
  translationUsages: number;
  tutorialVideoViews: number;
  practiceSessions: number;
  averageByDifficulty: { [key: string]: number };
  attemptsByDifficultyCount: { [key: string]: number };
  recentAverage?: number;
  performanceTrend?: string;
}): {
  summary: string;
  strengths: string[];
  improvements: string[];
  recommendations: string[];
  motivation: string;
} {
  const {
    totalAttempts,
    overallAverage,
    bestScore,
    lessonsViewed,
    lessonsCompleted,
    activeDays,
    translationUsages,
    tutorialVideoViews,
    practiceSessions,
    averageByDifficulty,
    attemptsByDifficultyCount,
    recentAverage,
    performanceTrend
  } = data;

  const completionRate = lessonsViewed > 0 ? (lessonsCompleted / lessonsViewed) * 100 : 0;
  const attemptsPerDay = activeDays > 0 ? totalAttempts / activeDays : 0;

  // Analyze difficulty performance
  const difficultyKeys = Object.keys(averageByDifficulty).filter(k => averageByDifficulty[k] !== undefined);
  const sortedDifficulties = difficultyKeys
    .map(k => ({ 
      name: k, 
      average: averageByDifficulty[k] || 0,
      attempts: attemptsByDifficultyCount[k] || 0 
    }))
    .sort((a, b) => b.average - a.average);
  
  const strongestDifficulty = sortedDifficulties.length > 0 && sortedDifficulties[0].attempts > 0 
    ? sortedDifficulties[0] 
    : null;
  const weakestDifficulty = sortedDifficulties.length > 0 && sortedDifficulties[sortedDifficulties.length - 1].attempts > 0
    ? sortedDifficulties[sortedDifficulties.length - 1]
    : null;
  
  const totalDifficultyAttempts = Object.values(attemptsByDifficultyCount).reduce((sum, count) => sum + (count || 0), 0);
  const mostAttemptedDifficulty = Object.entries(attemptsByDifficultyCount)
    .filter(([_, count]) => (count || 0) > 0)
    .sort((a, b) => (b[1] || 0) - (a[1] || 0))[0];

  // Calculate recent performance comparison
  const recentImprovement = recentAverage !== undefined && recentAverage !== null 
    ? recentAverage - overallAverage 
    : null;
  const recentImprovementPercent = recentImprovement !== null ? Math.abs(recentImprovement) : null;

  // Generate CONCISE summary with key insights (max 150 words, English only)
  let summary = "";
  if (totalAttempts === 0) {
    summary = `Welcome to Expressora! Start your sign language learning journey by taking your first quiz.`;
  } else if (totalAttempts < 5) {
    summary = `Great start! ${totalAttempts} quiz attempt${totalAttempts > 1 ? 's' : ''} with ${overallAverage.toFixed(1)}% average. `;
    if (strongestDifficulty && strongestDifficulty.attempts > 0) {
      summary += `Strong in ${strongestDifficulty.name} (${strongestDifficulty.average.toFixed(1)}%). `;
    }
    summary += `Keep practicing to improve your sign language skills!`;
  } else {
    // Key metrics only
    summary = `${totalAttempts} quiz attempts with ${overallAverage.toFixed(1)}% average. `;
    
    // Recent trend (ONLY IF SIGNIFICANT)
    if (recentAverage !== null && recentAverage !== undefined && recentImprovementPercent !== null && recentImprovementPercent >= 5) {
      if (performanceTrend === "improving") {
        summary += `Recent ${recentAverage.toFixed(1)}% (+${recentImprovementPercent.toFixed(1)}%) shows improvement! `;
      } else if (performanceTrend === "declining") {
        summary += `Recent ${recentAverage.toFixed(1)}% (-${recentImprovementPercent.toFixed(1)}%) - review needed. `;
      }
    }
    
    // Strongest difficulty (ONLY IF NOTABLE)
    if (strongestDifficulty && strongestDifficulty.attempts >= 2 && strongestDifficulty.average >= 80) {
      summary += `Strongest in ${strongestDifficulty.name} (${strongestDifficulty.average.toFixed(1)}%). `;
    }
    
    summary += `Best score: ${bestScore.toFixed(1)}%.`;
  }

  // Generate strengths with enhanced difficulty analysis (LIMIT TO TOP 5, English only)
  const strengths: string[] = [];
  if (bestScore >= 90) {
    strengths.push(`Outstanding best score: ${bestScore.toFixed(1)}%`);
  } else if (bestScore >= 80 && strengths.length < 5) {
    strengths.push(`Strong best score: ${bestScore.toFixed(1)}%`);
  }
  
  // Difficulty-based strengths (PRIORITIZE)
  if (strongestDifficulty && strongestDifficulty.attempts >= 2 && strengths.length < 5) {
    if (strongestDifficulty.average >= 85) {
      strengths.push(`Excellent in ${strongestDifficulty.name}: ${strongestDifficulty.average.toFixed(1)}% average (${strongestDifficulty.attempts} attempts)`);
    } else if (strongestDifficulty.average >= 75 && strengths.length < 5) {
      strengths.push(`Strong in ${strongestDifficulty.name}: ${strongestDifficulty.average.toFixed(1)}% average (${strongestDifficulty.attempts} attempts)`);
    }
  }
  
  // Recent performance strength (ONLY IF SIGNIFICANT)
  if (recentAverage !== null && recentAverage !== undefined && performanceTrend === "improving" && recentImprovementPercent !== null && recentImprovementPercent >= 3 && strengths.length < 5) {
    strengths.push(`Improving: Recent ${recentAverage.toFixed(1)}% vs ${overallAverage.toFixed(1)}% overall (+${recentImprovementPercent.toFixed(1)}%)`);
  }
  
  // Practice consistency (ONLY IF SIGNIFICANT)
  if (totalAttempts >= 10 && strengths.length < 5) {
    strengths.push(`Consistent practice: ${totalAttempts} attempts`);
  } else if (totalAttempts >= 5 && activeDays >= 7 && strengths.length < 5) {
    strengths.push(`Regular learning: ${totalAttempts} attempts over ${activeDays} days`);
  }
  
  if (activeDays >= 7 && attemptsPerDay >= 1 && strengths.length < 5) {
    strengths.push(`Active learning: ${activeDays} days, ${attemptsPerDay.toFixed(1)} attempts/day`);
  }
  
  if (lessonsCompleted > 0 && completionRate >= 80 && strengths.length < 5) {
    strengths.push(`High completion: ${lessonsCompleted}/${lessonsViewed} lessons (${completionRate.toFixed(1)}%)`);
  } else if (lessonsCompleted > 0 && strengths.length < 5) {
    strengths.push(`Completed ${lessonsCompleted} lesson${lessonsCompleted > 1 ? 's' : ''}`);
  }
  
  // Sign language tutorial videos (ONLY IF SIGNIFICANT)
  if (tutorialVideoViews >= 5 && strengths.length < 5) {
    strengths.push(`Watched ${tutorialVideoViews} sign language tutorial video${tutorialVideoViews > 1 ? 's' : ''}`);
  }
  
  if (practiceSessions > 0 && strengths.length < 5) {
    strengths.push(`Completed ${practiceSessions} practice session${practiceSessions > 1 ? 's' : ''}`);
  }
  
  if (strengths.length === 0) {
    strengths.push(`Getting started: ${totalAttempts} attempt${totalAttempts > 1 ? 's' : ''}`);
  }
  
  // Keep only top 5
  const finalStrengths = strengths.slice(0, 5);

  // Generate improvements with enhanced difficulty analysis (LIMIT TO TOP 5, English only)
  const improvements: string[] = [];
  
  if (overallAverage < 70 && improvements.length < 5) {
    improvements.push(`Average ${overallAverage.toFixed(1)}% - target 70%+`);
  } else if (overallAverage < 80 && improvements.length < 5) {
    improvements.push(`Average ${overallAverage.toFixed(1)}% - aim for 80%+`);
  }
  
  // Difficulty-specific improvements (PRIORITIZE)
  if (weakestDifficulty && weakestDifficulty.attempts >= 2 && weakestDifficulty.average < overallAverage - 10 && improvements.length < 5) {
    improvements.push(`Focus on ${weakestDifficulty.name}: ${weakestDifficulty.average.toFixed(1)}% (${weakestDifficulty.attempts} attempts) - below overall ${overallAverage.toFixed(1)}%`);
  }
  
  // Recent performance decline (ONLY IF SIGNIFICANT)
  if (recentAverage !== null && recentAverage !== undefined && performanceTrend === "declining" && recentImprovementPercent !== null && recentImprovementPercent >= 5 && improvements.length < 5) {
    improvements.push(`Recent drop: ${recentAverage.toFixed(1)}% vs ${overallAverage.toFixed(1)}% overall (-${recentImprovementPercent.toFixed(1)}%). Review lessons`);
  }
  
  if (completionRate < 50 && lessonsViewed > 0 && improvements.length < 5) {
    improvements.push(`Complete ${lessonsViewed - lessonsCompleted} more lessons (${completionRate.toFixed(1)}% done)`);
  } else if (completionRate >= 50 && completionRate < 80 && lessonsViewed > lessonsCompleted && improvements.length < 5) {
    improvements.push(`Complete remaining ${lessonsViewed - lessonsCompleted} lessons to reach 80%+`);
  }
  
  if (totalAttempts < 5 && improvements.length < 5) {
    improvements.push(`More practice needed: ${totalAttempts} attempts. Target: 5+`);
  } else if (totalAttempts < 10 && overallAverage < 75 && improvements.length < 5) {
    improvements.push(`More practice: ${totalAttempts} attempts. Aim for 10+ attempts`);
  }
  
  if (activeDays < 3 && totalAttempts > 0 && improvements.length < 5) {
    improvements.push(`Practice more regularly: ${attemptsPerDay.toFixed(1)} attempts/day`);
  }
  
  // Difficulty distribution improvements
  if (mostAttemptedDifficulty && totalDifficultyAttempts >= 5 && improvements.length < 5) {
    const mostAttemptedPercent = totalDifficultyAttempts > 0 
      ? ((mostAttemptedDifficulty[1] || 0) / totalDifficultyAttempts * 100).toFixed(0)
      : "0";
    if (parseFloat(mostAttemptedPercent) > 70) {
      improvements.push(`Diversify: ${mostAttemptedPercent}% attempts in ${mostAttemptedDifficulty[0]}. Try other difficulties`);
    }
  }
  
  // Sign language tutorial videos
  if (tutorialVideoViews < 3 && overallAverage < 80 && improvements.length < 5) {
    improvements.push(`Watch more sign language tutorial videos: ${tutorialVideoViews} viewed`);
  }
  
  if (practiceSessions === 0 && totalAttempts >= 5 && improvements.length < 5) {
    improvements.push(`Try practice sessions to reinforce learning`);
  }
  
  if (improvements.length === 0) {
    improvements.push(`Continue practicing to maintain scores`);
  }
  
  // Keep only top 5
  const finalImprovements = improvements.slice(0, 5);

  // Generate recommendations with data-driven insights (LIMIT TO TOP 5, English only)
  const recommendations: string[] = [];
  
  if (overallAverage < 80 && recommendations.length < 5) {
    if (lessonsCompleted > 0 && overallAverage < 70) {
      recommendations.push(`Review ${lessonsCompleted} completed lessons before quizzes to improve from ${overallAverage.toFixed(1)}%`);
    } else {
      recommendations.push(`Review lessons to improve from ${overallAverage.toFixed(1)}% to 80%+`);
    }
  }
  
  // Difficulty-specific recommendations (PRIORITIZE)
  if (weakestDifficulty && weakestDifficulty.attempts >= 2 && recommendations.length < 5) {
    const diffName = weakestDifficulty.name.toLowerCase();
    recommendations.push(`Focus on ${weakestDifficulty.name}: Review ${diffName}-level lessons (${weakestDifficulty.average.toFixed(1)}% average)`);
  }
  
  // Next level recommendation (ONLY IF EXCELLING)
  if (strongestDifficulty && strongestDifficulty.attempts >= 3 && strongestDifficulty.average >= 85) {
    const nextDifficulty = getNextDifficulty(strongestDifficulty.name);
    if (nextDifficulty && recommendations.length < 5) {
      recommendations.push(`Try ${nextDifficulty} difficulty! Mastered ${strongestDifficulty.name} (${strongestDifficulty.average.toFixed(1)}%)`);
    }
  }
  
  if (lessonsViewed > lessonsCompleted && recommendations.length < 5) {
    recommendations.push(`Complete ${lessonsViewed - lessonsCompleted} started lessons`);
  }
  
  // Sign language tutorial videos
  if (tutorialVideoViews < 3 && overallAverage < 80 && recommendations.length < 5) {
    recommendations.push(`Watch more sign language tutorial videos (${tutorialVideoViews} viewed) to improve your ${overallAverage.toFixed(1)}% average`);
  } else if (tutorialVideoViews >= 5 && overallAverage < 75 && recommendations.length < 5) {
    recommendations.push(`Combine sign language tutorial videos with practice sessions. Watched ${tutorialVideoViews} videos but average is ${overallAverage.toFixed(1)}%`);
  }
  
  if (practiceSessions === 0 && totalAttempts >= 3 && recommendations.length < 5) {
    recommendations.push(`Try practice sessions before quizzes to boost scores`);
  }
  
  // Recent performance recommendations
  if (recentAverage !== null && recentAverage !== undefined && performanceTrend === "declining" && recommendations.length < 5) {
    recommendations.push(`Review recent lessons - scores dropped to ${recentAverage.toFixed(1)}%`);
  }
  
  if (recommendations.length === 0) {
    recommendations.push(`Keep up the great work! Continue practicing regularly`);
  }
  
  // Keep only top 5
  const finalRecommendations = recommendations.slice(0, 5);

  // Generate motivation (ENGLISH ONLY)
  let motivation = "";
  if (overallAverage >= 85) {
    motivation = `Excellent work! Your ${overallAverage.toFixed(1)}% average across ${totalAttempts} attempts shows mastery. Keep up this amazing progress!`;
  } else if (overallAverage >= 70) {
    motivation = `Good progress! Your ${overallAverage.toFixed(1)}% average is solid. With ${totalAttempts} attempts, you're on track to reach the next level!`;
  } else if (totalAttempts > 0) {
    motivation = `You're on the right track! Your ${overallAverage.toFixed(1)}% average with ${totalAttempts} attempts shows you're learning. Keep practicing and you'll see improvement!`;
  } else {
    motivation = `Ready to start? Take your first quiz and begin your sign language learning journey. Every attempt helps you learn and improve!`;
  }
  
  // Add recent improvement encouragement if significant
  if (recentAverage !== null && recentAverage !== undefined && performanceTrend === "improving" && recentImprovementPercent !== null && recentImprovementPercent >= 5) {
    motivation = `Great improvement! Your recent ${recentAverage.toFixed(1)}% average is ${recentImprovementPercent.toFixed(1)}% higher than your overall ${overallAverage.toFixed(1)}%. Keep up this momentum!`;
  }

  return {
    summary,
    strengths: finalStrengths,
    improvements: finalImprovements,
    recommendations: finalRecommendations,
    motivation
  };
}

// AI-powered assessment analysis endpoint
app.post("/analyze-assessment", async (req: Request, res: Response) => {
  const requestId = Math.random().toString(36).substring(7);
  console.log(`📊 [${requestId}] Received assessment analysis request`);
  
  try {
    const {
      totalAttempts,
      overallAverage,
      bestScore,
      lessonsViewed,
      lessonsCompleted,
      activeDays,
      translationUsages,
      tutorialVideoViews,
      practiceSessions,
      attemptsByDifficulty,
      averageByDifficulty,
      recentAverage,
      performanceTrend,
      attemptsByDifficultyCount
    } = req.body;

    console.log(`📊 [${requestId}] Assessment data received:`, {
      totalAttempts,
      overallAverage,
      bestScore,
      lessonsViewed,
      lessonsCompleted,
      activeDays,
      hasRecentAverage: recentAverage !== undefined,
      hasPerformanceTrend: performanceTrend !== undefined
    });

    // Validate required data first
    if (totalAttempts === undefined || overallAverage === undefined || bestScore === undefined) {
      console.error(`❌ [${requestId}] Missing required assessment data`);
      console.error(`❌ [${requestId}] Received data:`, JSON.stringify(req.body).substring(0, 500));
      return res.status(400).json({
        success: false,
        message: "Missing required assessment data. Please ensure all fields are provided."
      });
    }

    // Check if we should use fallback (no AI or quota exceeded)
    const quotaStatus = getQuotaStatus();
    const useFallback = !genAI || quotaStatus.count >= FREE_TIER_DAILY_LIMIT;
    
    if (useFallback) {
      console.log(`⚠️  [${requestId}] AI unavailable or quota exceeded (${quotaStatus.count}/${FREE_TIER_DAILY_LIMIT}). Using fallback assessment analysis.`);
    }

    // Use fallback if AI is unavailable
    if (useFallback) {
      console.log(`🔄 [${requestId}] Generating fallback assessment analysis...`);
      
      try {
        const fallbackAnalysis = generateFallbackAssessment({
          totalAttempts: totalAttempts || 0,
          overallAverage: overallAverage || 0,
          bestScore: bestScore || 0,
          lessonsViewed: lessonsViewed || 0,
          lessonsCompleted: lessonsCompleted || 0,
          activeDays: activeDays || 0,
          translationUsages: translationUsages || 0,
          tutorialVideoViews: tutorialVideoViews || 0,
          practiceSessions: practiceSessions || 0,
          averageByDifficulty: averageByDifficulty || {},
          attemptsByDifficultyCount: attemptsByDifficultyCount || attemptsByDifficulty || {},
          recentAverage: recentAverage,
          performanceTrend: performanceTrend
        });

        console.log(`✅ [${requestId}] Fallback assessment analysis generated successfully`);
        return res.json({
          success: true,
          analysis: fallbackAnalysis,
          fromFallback: true
        });
      } catch (fallbackError: any) {
        console.error(`❌ [${requestId}] Error generating fallback analysis:`, fallbackError.message);
        console.error(`❌ [${requestId}] Fallback error stack:`, fallbackError.stack);
        // Continue to try AI if fallback fails (shouldn't happen, but just in case)
        console.log(`🔄 [${requestId}] Fallback failed, attempting AI analysis...`);
      }
    }

    // Try AI analysis
    try {
      // Get available model
      let model: any;
      let modelName: string;
      try {
        const modelResult = await getAvailableModel();
        model = modelResult.model;
        modelName = modelResult.modelName;
        console.log(`🤖 [${requestId}] Using model: ${modelName} for assessment analysis`);
      } catch (modelError: any) {
        console.error(`❌ [${requestId}] No AI models available for assessment analysis: ${modelError.message}`);
        console.error(`❌ [${requestId}] Model error stack:`, modelError.stack);
        
        // Use fallback if model fails
        console.log(`🔄 [${requestId}] Using fallback assessment due to model unavailability`);
        const fallbackAnalysis = generateFallbackAssessment({
          totalAttempts: totalAttempts || 0,
          overallAverage: overallAverage || 0,
          bestScore: bestScore || 0,
          lessonsViewed: lessonsViewed || 0,
          lessonsCompleted: lessonsCompleted || 0,
          activeDays: activeDays || 0,
          translationUsages: translationUsages || 0,
          tutorialVideoViews: tutorialVideoViews || 0,
          practiceSessions: practiceSessions || 0,
          averageByDifficulty: averageByDifficulty || {},
          attemptsByDifficultyCount: attemptsByDifficultyCount || attemptsByDifficulty || {},
          recentAverage: recentAverage,
          performanceTrend: performanceTrend
        });

        return res.json({
          success: true,
          analysis: fallbackAnalysis,
          fromFallback: true
        });
      }

      // Validate and sanitize input data
      const safeTotalAttempts = totalAttempts || 0;
      const safeOverallAverage = overallAverage || 0;
      const safeBestScore = bestScore || 0;
      const safeLessonsViewed = lessonsViewed || 0;
      const safeLessonsCompleted = lessonsCompleted || 0;
      const safeActiveDays = activeDays || 0;
      const safeTranslationUsages = translationUsages || 0;
      const safeTutorialVideoViews = tutorialVideoViews || 0;
      const safePracticeSessions = practiceSessions || 0;
      const safeAverageByDifficulty = averageByDifficulty || {};
      const safeAttemptsByDifficultyCount = attemptsByDifficultyCount || attemptsByDifficulty || {};

      // Calculate additional metrics for better analysis
      const completionRate = safeLessonsViewed > 0 ? ((safeLessonsCompleted / safeLessonsViewed) * 100).toFixed(1) : "0";
      const attemptsPerDay = safeActiveDays > 0 ? (safeTotalAttempts / safeActiveDays).toFixed(1) : "0";
      
      // Format difficulty performance data
      let difficultyPerformanceData = 'No attempts by difficulty';
      try {
        if (safeAttemptsByDifficultyCount && Object.keys(safeAttemptsByDifficultyCount).length > 0) {
        difficultyPerformanceData = Object.entries(safeAttemptsByDifficultyCount)
          .map(([difficulty, count]: [string, any]) => {
            const avg = safeAverageByDifficulty?.[difficulty] || 0;
            const countNum = typeof count === 'number' ? count : (typeof count === 'string' ? parseInt(count) || 0 : 0);
            const avgNum = typeof avg === 'number' ? avg : (typeof avg === 'string' ? parseFloat(avg) || 0 : 0);
            return `- ${difficulty}: ${countNum} attempt(s), Average: ${avgNum.toFixed(1)}%`;
          })
          .join('\n');
      } else if (safeAverageByDifficulty && Object.keys(safeAverageByDifficulty).length > 0) {
        difficultyPerformanceData = Object.entries(safeAverageByDifficulty)
          .map(([difficulty, avg]: [string, any]) => {
            const avgNum = typeof avg === 'number' ? avg : (typeof avg === 'string' ? parseFloat(avg) || 0 : 0);
            return `- ${difficulty}: Average: ${avgNum.toFixed(1)}%`;
          })
          .join('\n');
      }
      } catch (formatError: any) {
        console.error(`❌ [${requestId}] Error formatting difficulty data:`, formatError.message);
        console.error(`❌ [${requestId}] Format error stack:`, formatError.stack);
        difficultyPerformanceData = 'No attempts by difficulty';
      }

      console.log(`📝 [${requestId}] Generating AI prompt...`);
      const prompt = `You are an AI assistant analyzing learning progress for Expressora: An AI-Powered Mobile Application for American and Filipino Sign Language.

CRITICAL: You MUST base your analysis ONLY on the actual data provided below. Be specific and accurate. Reference actual numbers and percentages in your analysis. DO NOT make generic statements - always mention the specific numbers.

ASSESSMENT DATA (ALL NUMBERS ARE ACCURATE - USE THEM IN YOUR ANALYSIS):
- Total Quiz Attempts: ${safeTotalAttempts}
- Overall Average Score: ${safeOverallAverage.toFixed(1)}%
- Best Score: ${safeBestScore.toFixed(1)}%
${recentAverage && typeof recentAverage === 'number' ? `- Recent Average (last 5 attempts): ${recentAverage.toFixed(1)}%` : ''}
${performanceTrend && typeof performanceTrend === 'string' ? `- Performance Trend: ${performanceTrend} (recent vs overall)` : ''}
- Lessons Viewed: ${safeLessonsViewed}
- Lessons Completed: ${safeLessonsCompleted}
- Completion Rate: ${completionRate}% (${safeLessonsCompleted}/${safeLessonsViewed} lessons completed)
- Active Learning Days: ${safeActiveDays}
- Average Attempts per Active Day: ${attemptsPerDay}
- Translation Feature Usage: ${safeTranslationUsages}
- Sign Language Tutorial Video Views: ${safeTutorialVideoViews}
- Practice Sessions: ${safePracticeSessions}

PERFORMANCE BY DIFFICULTY (ACCURATE DATA):
${difficultyPerformanceData}

MANDATORY INSTRUCTIONS FOR ACCURATE ANALYSIS:
1. MANDATORY: Reference specific numbers from the data above in EVERY sentence. Example: "With ${safeTotalAttempts} quiz attempts, your average of ${safeOverallAverage.toFixed(1)}% shows..." NOT just "Your scores are good". Every statement must include actual numbers.

2. DIFFICULTY ANALYSIS (CRITICAL):
   - Identify their STRONGEST difficulty (highest average with at least 2 attempts): Mention specific difficulty name, average percentage, and attempt count
   - Identify their WEAKEST difficulty (lowest average with at least 2 attempts): Mention specific difficulty name, average percentage, attempt count, and how it compares to overall average
   - Analyze difficulty distribution: If one difficulty has >60% of attempts, mention this pattern
   - If they're excelling in one difficulty (85%+), suggest trying the next difficulty level (Easy→Medium→Difficult→Pro)

3. RECENT PERFORMANCE ANALYSIS:
   ${recentAverage && typeof recentAverage === 'number' ? `- Compare recentAverage (${recentAverage.toFixed(1)}%) with overallAverage (${safeOverallAverage.toFixed(1)}%)
   - Calculate the difference: ${(recentAverage - safeOverallAverage).toFixed(1)}% ${recentAverage > safeOverallAverage ? 'higher' : 'lower'}
   - If difference >= 5%, emphasize this significant change with exact numbers
   - ${performanceTrend === 'improving' ? 'Highlight their improvement trend with specific percentages' : performanceTrend === 'declining' ? 'Address the decline with constructive recommendations and exact numbers' : 'Note the stability with both averages'}
   ` : '- Insufficient data for recent performance comparison (need at least 5 attempts)'}

4. ${performanceTrend && typeof performanceTrend === 'string' ? `Performance trend is "${performanceTrend}". Use this to provide specific insights with exact numbers comparing recent vs overall performance.` : ''}

5. COMPLETION RATE ANALYSIS:
   - Completion rate: ${completionRate}% (${safeLessonsCompleted}/${safeLessonsViewed} lessons)
   - ${completionRate !== "0" && parseFloat(completionRate) < 50 ? `Low completion rate. Mention they've viewed ${safeLessonsViewed} lessons but only completed ${safeLessonsCompleted}. Recommend completing the ${safeLessonsViewed - safeLessonsCompleted} remaining lessons.` : completionRate !== "0" && parseFloat(completionRate) < 80 ? `Good progress. They've completed ${safeLessonsCompleted} of ${safeLessonsViewed} lessons. Suggest completing remaining ${safeLessonsViewed - safeLessonsCompleted} lessons.` : completionRate !== "0" ? `Excellent completion rate! They've completed ${safeLessonsCompleted} of ${safeLessonsViewed} lessons (${completionRate}%).` : 'No lessons viewed yet.'}

6. PRACTICE PATTERNS:
   - ${safeActiveDays} active days with ${safeTotalAttempts} attempts = ${attemptsPerDay} attempts per day
   - ${parseFloat(attemptsPerDay) >= 2 ? `Intensive practice pattern: ${attemptsPerDay} attempts per day shows strong dedication` : parseFloat(attemptsPerDay) < 1 ? `Low practice frequency: ${attemptsPerDay} attempts per day. Recommend increasing to 1+ per day` : `Regular practice: ${attemptsPerDay} attempts per day shows consistent learning`}

7. ENGAGEMENT METRICS:
   - Translation usage: ${safeTranslationUsages} time${safeTranslationUsages > 1 ? 's' : ''} ${safeTranslationUsages > 0 ? '(good use of learning tools!)' : '(suggest using this feature)'}
   - Sign language tutorial videos: ${safeTutorialVideoViews} viewed ${safeTutorialVideoViews >= 5 ? '(excellent! shows commitment to learning sign language)' : safeTutorialVideoViews >= 3 ? '(good, could watch more sign language tutorials)' : '(suggest watching more sign language tutorials to improve)'}. IMPORTANT: When mentioning tutorial videos in responses, always specify "sign language tutorial videos".
   - Practice sessions: ${safePracticeSessions} ${safePracticeSessions > 0 ? '(great reinforcement tool usage!)' : '(suggest trying practice sessions)'}

8. USE ACTUAL NUMBERS IN EVERY POINT:
   - Strengths: "Your ${safeBestScore.toFixed(1)}% best score" NOT "great best score"
   - Improvements: "Your ${safeOverallAverage.toFixed(1)}% average could reach 80%+" NOT "improve your average"
   - Recommendations: "Complete the ${safeLessonsViewed - safeLessonsCompleted} remaining lessons" NOT "complete more lessons"

9. BE SPECIFIC ABOUT DIFFICULTY PERFORMANCE:
   ${Object.keys(safeAverageByDifficulty || {}).length > 0 ? Object.entries(safeAverageByDifficulty || {}).map(([diff, avg]: [string, any]) => {
     const avgNum = typeof avg === 'number' ? avg : (typeof avg === 'string' ? parseFloat(avg) || 0 : 0);
     const countNum = safeAttemptsByDifficultyCount?.[diff] || 0;
     const count = typeof countNum === 'number' ? countNum : (typeof countNum === 'string' ? parseInt(countNum) || 0 : 0);
     return `- ${diff}: ${avgNum.toFixed(1)}% average (${count} attempts)`;
   }).join('\n   ') : '- No difficulty-specific data available'}
   - Mention if one difficulty is significantly above/below their overall average (10%+ difference)
   - If they have 85%+ in one difficulty with 3+ attempts, suggest advancing to next level (Easy→Medium→Difficult→Pro)

10. DATA-DRIVEN ENCOURAGEMENT:
   - Base motivation on actual numbers, not generic praise
   - If overallAverage >= 85: "Excellent ${safeOverallAverage.toFixed(1)}% average across ${safeTotalAttempts} attempts shows mastery!"
   - If overallAverage 70-84: "Good ${safeOverallAverage.toFixed(1)}% average. With ${safeTotalAttempts} attempts, you're on track for 85%+!"
   - If overallAverage < 70: "Your ${safeOverallAverage.toFixed(1)}% average with ${safeTotalAttempts} attempts shows progress. Target 70%+ with more practice!"

11. CORRELATION INSIGHTS:
   - If tutorialVideoViews >= 5 and overallAverage < 75: "You've watched ${safeTutorialVideoViews} sign language tutorial videos but average is ${safeOverallAverage.toFixed(1)}%. Try practice sessions to apply the sign language knowledge you've learned." Always specify "sign language tutorial videos".
   - If lessonsCompleted >= 5 and overallAverage < 70: "You've completed ${safeLessonsCompleted} lessons but average is ${safeOverallAverage.toFixed(1)}%. Review completed lessons before quizzes."
   - If totalAttempts >= 10 and recentAverage && recentAverage > safeOverallAverage + 5: "Excellent improvement! Your ${safeTotalAttempts} attempts show recent surge to ${recentAverage.toFixed(1)}% vs ${safeOverallAverage.toFixed(1)}% overall."

Respond ONLY in valid JSON format (no markdown):
{
  "summary": "CONCISE summary (max 150 words) with key numbers in ENGLISH ONLY. Include: overall average, total attempts, recent trend if significant, and strongest difficulty if notable. Be brief but accurate.",
  "strengths": ["MAX 5 most important strengths with numbers in ENGLISH ONLY (e.g., '${safeBestScore.toFixed(1)}% best score')", "strength2", "strength3", "strength4", "strength5"],
  "improvements": ["MAX 5 most critical improvements with numbers in ENGLISH ONLY (e.g., 'Average ${safeOverallAverage.toFixed(1)}% - target 80%+')", "improvement2", "improvement3", "improvement4", "improvement5"],
  "recommendations": ["MAX 5 most actionable recommendations with numbers in ENGLISH ONLY. When mentioning tutorial videos, specify they are SIGN LANGUAGE tutorial videos", "recommendation2", "recommendation3", "recommendation4", "recommendation5"],
  "motivation": "Brief encouraging message (max 50 words) with key numbers in ENGLISH ONLY - no Tagalog"
}

IMPORTANT LENGTH CONSTRAINTS:
- Summary: Maximum 150 words. Focus on key metrics only. ENGLISH ONLY.
- Strengths: Maximum 5 items. Prioritize most impressive achievements. ENGLISH ONLY.
- Improvements: Maximum 5 items. Focus on most impactful areas. ENGLISH ONLY.
- Recommendations: Maximum 5 items. Include most actionable advice. ENGLISH ONLY. Specify "sign language tutorial videos" not just "tutorial videos".
- Motivation: Maximum 50 words. ENGLISH ONLY - no Tagalog translation needed. Keep it inspiring but concise.
- Each item should be 1 sentence with specific numbers - no lengthy explanations.
- ALL TEXT MUST BE IN ENGLISH - NO TAGALOG TRANSLATIONS.`;

      const maxRetries = shouldUseConservativeMode() ? 1 : 2;
      const baseDelay = shouldUseConservativeMode() ? 3000 : 2000;

      console.log(`🔄 [${requestId}] Calling AI model (max retries: ${maxRetries})...`);
      const result = await retryWithBackoff(async () => {
        return await model.generateContent(prompt);
      }, maxRetries, baseDelay);

      console.log(`✅ [${requestId}] AI model responded successfully`);
      const response = await result.response;
      const text = response.text();
      console.log(`📄 [${requestId}] AI response length: ${text.length} characters`);

      // Extract JSON from response
      console.log(`🔄 [${requestId}] Parsing AI response...`);
      let jsonText = text.trim();
      if (jsonText.startsWith("```json")) {
        jsonText = jsonText.substring(7);
      }
      if (jsonText.startsWith("```")) {
        jsonText = jsonText.substring(3);
      }
      if (jsonText.endsWith("```")) {
        jsonText = jsonText.substring(0, jsonText.length - 3);
      }
      jsonText = jsonText.trim();

      // Try to parse JSON with better error handling
      let analysis;
      try {
        analysis = JSON.parse(jsonText);
        console.log(`✅ [${requestId}] AI response parsed successfully`);
        
        // Validate required fields
        if (!analysis.summary || !analysis.strengths || !analysis.improvements || !analysis.recommendations || !analysis.motivation) {
          console.error(`❌ [${requestId}] AI response missing required fields`);
          console.error(`❌ [${requestId}] Analysis object:`, JSON.stringify(analysis));
          throw new Error("AI response missing required fields. Response format may be invalid.");
        }
        
        console.log(`✅ [${requestId}] AI analysis validation passed`);
      } catch (parseError: any) {
        console.error(`❌ [${requestId}] Failed to parse AI response as JSON:`, parseError.message);
        console.error(`❌ [${requestId}] Parse error stack:`, parseError.stack);
        console.error(`❌ [${requestId}] Raw AI response (first 1000 chars):`, jsonText.substring(0, 1000));
        
        // Use fallback if AI response parsing fails
        console.log(`🔄 [${requestId}] Using fallback due to AI parsing error`);
        const fallbackAnalysis = generateFallbackAssessment({
          totalAttempts: safeTotalAttempts,
          overallAverage: safeOverallAverage,
          bestScore: safeBestScore,
          lessonsViewed: safeLessonsViewed,
          lessonsCompleted: safeLessonsCompleted,
          activeDays: safeActiveDays,
          translationUsages: safeTranslationUsages,
          tutorialVideoViews: safeTutorialVideoViews,
          practiceSessions: safePracticeSessions,
          averageByDifficulty: safeAverageByDifficulty,
          attemptsByDifficultyCount: safeAttemptsByDifficultyCount,
          recentAverage: recentAverage,
          performanceTrend: performanceTrend
        });

        return res.json({
          success: true,
          analysis: fallbackAnalysis,
          fromFallback: true
        });
      }

      console.log(`✅ [${requestId}] Returning AI analysis`);
      return res.json({
        success: true,
        analysis: analysis,
        fromFallback: false
      });
    } catch (aiError: any) {
      // If AI analysis fails, use fallback
      console.error(`❌ [${requestId}] AI analysis failed:`, aiError.message);
      console.error(`❌ [${requestId}] AI error stack:`, aiError.stack);
      console.log(`🔄 [${requestId}] Falling back to non-AI assessment...`);
      
      try {
        const fallbackAnalysis = generateFallbackAssessment({
          totalAttempts: totalAttempts || 0,
          overallAverage: overallAverage || 0,
          bestScore: bestScore || 0,
          lessonsViewed: lessonsViewed || 0,
          lessonsCompleted: lessonsCompleted || 0,
          activeDays: activeDays || 0,
          translationUsages: translationUsages || 0,
          tutorialVideoViews: tutorialVideoViews || 0,
          practiceSessions: practiceSessions || 0,
          averageByDifficulty: averageByDifficulty || {},
          attemptsByDifficultyCount: attemptsByDifficultyCount || attemptsByDifficulty || {},
          recentAverage: recentAverage,
          performanceTrend: performanceTrend
        });

        console.log(`✅ [${requestId}] Fallback analysis generated successfully after AI failure`);
        return res.json({
          success: true,
          analysis: fallbackAnalysis,
          fromFallback: true
        });
      } catch (fallbackError: any) {
        console.error(`❌ [${requestId}] Fallback also failed:`, fallbackError.message);
        console.error(`❌ [${requestId}] Fallback error stack:`, fallbackError.stack);
        throw fallbackError;
      }
    }

  } catch (error: any) {
    // Catch any errors from the outer try block (including destructuring, validation, AI errors that weren't caught, etc.)
    const errorRequestId = requestId || Math.random().toString(36).substring(7);
    console.error(`❌ [${errorRequestId}] Error in assessment endpoint:`, error.message);
    console.error(`❌ [${errorRequestId}] Error stack:`, error.stack);
    console.error(`❌ [${errorRequestId}] Error details:`, {
      name: error.name,
      message: error.message,
      stack: error.stack?.substring(0, 500)
    });
    console.error(`❌ [${errorRequestId}] Request body:`, req.body ? JSON.stringify(req.body).substring(0, 500) : "No body");

    let errorMessage = "Failed to analyze assessment";
    let statusCode = 500;

    if (error.message?.includes("quota") || error.message?.includes("Quota")) {
      const quotaStatus = getQuotaStatus();
      const resetTime = quotaStatus.willResetAt.toLocaleString("en-US", { timeZone: "Asia/Manila" });
      errorMessage = `API quota exceeded. Please try again after ${resetTime} (${quotaStatus.hoursUntilReset} hour(s) from now).`;
      statusCode = 503;
    } else if (error.message?.includes("API key not valid") || error.message?.includes("API_KEY_INVALID")) {
      errorMessage = "Invalid API key. Please check your GEMINI_API_KEY in .env file.";
      statusCode = 503;
    } else if (error.message?.includes("parse") || error.message?.includes("JSON")) {
      errorMessage = `AI response parsing error: ${error.message}. Please try again.`;
      statusCode = 500;
    } else {
      errorMessage = `Failed to analyze assessment: ${error.message || 'Unknown error'}`;
    }

    // Try fallback as last resort (even if variables might not be defined)
    try {
      console.log(`🔄 [${errorRequestId}] Attempting fallback after error...`);
      
      // Get data from req.body directly (variables might not be in scope in catch block)
      const fallbackData = {
        totalAttempts: req.body?.totalAttempts ?? 0,
        overallAverage: req.body?.overallAverage ?? 0,
        bestScore: req.body?.bestScore ?? 0,
        lessonsViewed: req.body?.lessonsViewed ?? 0,
        lessonsCompleted: req.body?.lessonsCompleted ?? 0,
        activeDays: req.body?.activeDays ?? 0,
        translationUsages: req.body?.translationUsages ?? 0,
        tutorialVideoViews: req.body?.tutorialVideoViews ?? 0,
        practiceSessions: req.body?.practiceSessions ?? 0,
        averageByDifficulty: req.body?.averageByDifficulty ?? {},
        attemptsByDifficultyCount: req.body?.attemptsByDifficultyCount ?? req.body?.attemptsByDifficulty ?? {},
        recentAverage: req.body?.recentAverage,
        performanceTrend: req.body?.performanceTrend
      };
      
      const fallbackAnalysis = generateFallbackAssessment(fallbackData);
      
      console.log(`✅ [${errorRequestId}] Fallback analysis generated successfully after error`);
      return res.json({
        success: true,
        analysis: fallbackAnalysis,
        fromFallback: true
      });
    } catch (finalFallbackError: any) {
      console.error(`❌ [${errorRequestId}] Final fallback also failed:`, finalFallbackError.message);
      console.error(`❌ [${errorRequestId}] Fallback error stack:`, finalFallbackError.stack);
      return res.status(statusCode).json({
        success: false,
        message: errorMessage
      });
    }
  }
});

// Cache for working model to avoid testing every time
let cachedModel: { model: any; modelName: string } | null = null;
let modelCacheExpiry: number = 0; // Timestamp when cache expires (1 hour)
const MODEL_CACHE_DURATION = 60 * 60 * 1000; // 1 hour in milliseconds

// Content moderation cache (saves API calls for free tier)
interface ModerationCacheEntry {
  result: { isApproved: boolean; isRejected: boolean; isFlagged?: boolean; isDeleted?: boolean; reason?: string; confidence?: number };
  timestamp: number;
}
const moderationCache = new Map<string, ModerationCacheEntry>();
const MODERATION_CACHE_DURATION = 6 * 60 * 60 * 1000; // 6 hours cache
const MAX_CACHE_SIZE = 1000; // Limit cache size to prevent memory issues

// Helper to generate cache key from content
function getModerationCacheKey(content: string, context?: string): string {
  const normalized = content.trim().toLowerCase().substring(0, 200); // First 200 chars
  const contextPart = context ? context.trim().toLowerCase().substring(0, 100) : "";
  return crypto.createHash('md5').update(normalized + contextPart).digest('hex');
}

// Helper to clean old cache entries
function cleanModerationCache(): void {
  const now = Date.now();
  let removed = 0;
  for (const [key, entry] of moderationCache.entries()) {
    if (now - entry.timestamp > MODERATION_CACHE_DURATION) {
      moderationCache.delete(key);
      removed++;
    }
  }
  // If cache is too large, remove oldest entries
  if (moderationCache.size > MAX_CACHE_SIZE) {
    const entries = Array.from(moderationCache.entries())
      .sort((a, b) => a[1].timestamp - b[1].timestamp);
    const toRemove = moderationCache.size - MAX_CACHE_SIZE;
    for (let i = 0; i < toRemove; i++) {
      moderationCache.delete(entries[i][0]);
      removed++;
    }
  }
  if (removed > 0) {
    console.log(`🧹 Cleaned ${removed} expired moderation cache entries`);
  }
}

// Clean cache every hour
setInterval(cleanModerationCache, 60 * 60 * 1000);

// Rate limiting tracking (optimized for free tier: 250 requests/day)
let requestCount = 0;
let requestWindowStart = Date.now();
const RATE_LIMIT_WINDOW = 60 * 1000; // 1 minute
const MAX_REQUESTS_PER_MINUTE = 3; // Very conservative for free tier (3 req/min = ~180/day, safe margin)

// Daily quota tracking (free tier: 250 requests/day)
let dailyRequestCount = 0;
let dailyQuotaResetTime = Date.now() + (24 * 60 * 60 * 1000); // 24 hours from now
const FREE_TIER_DAILY_LIMIT = 200; // Use 200 instead of 250 to have safety margin
const QUOTA_WARNING_THRESHOLD = 150; // Warn when we reach 150 requests (75% of limit)
const QUOTA_CRITICAL_THRESHOLD = 180; // Critical level - reduce retries and use fastest model only

// Get quota status and reset time info
function getQuotaStatus(): { count: number; limit: number; remaining: number; percentage: number; hoursUntilReset: number; willResetAt: Date } {
  const now = Date.now();
  
  // Reset daily quota if 24 hours have passed
  if (now >= dailyQuotaResetTime) {
    dailyRequestCount = 0;
    dailyQuotaResetTime = now + (24 * 60 * 60 * 1000);
    console.log(`🔄 Daily quota reset! Gemini Flash and Pro are available again. Starting fresh: 0/${FREE_TIER_DAILY_LIMIT} requests.`);
  }
  
  const remaining = FREE_TIER_DAILY_LIMIT - dailyRequestCount;
  const percentage = Math.round((dailyRequestCount / FREE_TIER_DAILY_LIMIT) * 100);
  const hoursUntilReset = Math.ceil((dailyQuotaResetTime - now) / (60 * 60 * 1000));
  const willResetAt = new Date(dailyQuotaResetTime);
  
  return {
    count: dailyRequestCount,
    limit: FREE_TIER_DAILY_LIMIT,
    remaining,
    percentage,
    hoursUntilReset,
    willResetAt
  };
}

// Check if we should use conservative settings (fewer retries, faster model)
function shouldUseConservativeMode(): boolean {
  const status = getQuotaStatus();
  return status.count >= QUOTA_CRITICAL_THRESHOLD;
}

// Helper function to check and enforce rate limiting (optimized for free tier)
function checkRateLimit(): void {
  const now = Date.now();
  
  // Reset daily quota if 24 hours have passed
  if (now >= dailyQuotaResetTime) {
    dailyRequestCount = 0;
    dailyQuotaResetTime = now + (24 * 60 * 60 * 1000); // Reset for next 24 hours
    console.log(`🔄 Daily quota reset. Starting fresh with 0/${FREE_TIER_DAILY_LIMIT} requests.`);
  }
  
  // Check daily quota first (most important for free tier)
  if (dailyRequestCount >= FREE_TIER_DAILY_LIMIT) {
    const hoursUntilReset = Math.ceil((dailyQuotaResetTime - now) / (60 * 60 * 1000));
    throw new Error(`Daily quota exceeded (${dailyRequestCount}/${FREE_TIER_DAILY_LIMIT}). Free tier limit reached. Please try again in ${hoursUntilReset} hour(s) or upgrade your plan.`);
  }
  
  // Reset per-minute window if needed
  if (now - requestWindowStart > RATE_LIMIT_WINDOW) {
    requestCount = 0;
    requestWindowStart = now;
  }
  
  // Check per-minute rate limit
  if (requestCount >= MAX_REQUESTS_PER_MINUTE) {
    const waitTime = RATE_LIMIT_WINDOW - (now - requestWindowStart);
    throw new Error(`Rate limit exceeded. Please wait ${Math.ceil(waitTime / 1000)} seconds before trying again.`);
  }
  
  // Increment counters
  requestCount++;
  dailyRequestCount++;
  
  // Log quota usage and warn when approaching limit
  const quotaStatus = getQuotaStatus();
  if (dailyRequestCount % 10 === 0 || dailyRequestCount >= QUOTA_WARNING_THRESHOLD) {
    const status = dailyRequestCount >= QUOTA_CRITICAL_THRESHOLD ? "🔴 CRITICAL" : 
                   dailyRequestCount >= QUOTA_WARNING_THRESHOLD ? "⚠️ WARNING" : "✅";
    const mode = shouldUseConservativeMode() ? " (Conservative mode: fewer retries)" : "";
    console.log(`📊 ${status} API Usage: ${quotaStatus.count}/${quotaStatus.limit} (${quotaStatus.percentage}%) - ${quotaStatus.remaining} remaining${mode}`);
    
    if (dailyRequestCount >= QUOTA_WARNING_THRESHOLD && dailyRequestCount < QUOTA_WARNING_THRESHOLD + 1) {
      console.log(`⚠️  Quota warning: Using conservative mode (fewer retries) to preserve quota.`);
      console.log(`⏰ Quota will reset in ${quotaStatus.hoursUntilReset} hour(s) at ${quotaStatus.willResetAt.toLocaleString()}`);
    }
    
    if (dailyRequestCount >= QUOTA_CRITICAL_THRESHOLD && dailyRequestCount < QUOTA_CRITICAL_THRESHOLD + 1) {
      console.log(`🔴 Quota critical: Using fastest model only, minimal retries.`);
      console.log(`⏰ Gemini Flash and Pro will work again after quota reset in ${quotaStatus.hoursUntilReset} hour(s).`);
    }
  }
}

// Helper function to extract retry delay from error message
function extractRetryDelay(error: any): number {
  // Try to extract retry delay from error message (format: "Please retry in X.XXXs")
  const retryMatch = error.message?.match(/retry in ([\d.]+)s/i);
  if (retryMatch) {
    return Math.ceil(parseFloat(retryMatch[1]) * 1000); // Convert to milliseconds
  }
  
  // Check for retryDelay in error details
  if (error.retryDelay) {
    return error.retryDelay;
  }
  
  // Default exponential backoff
  return 5000; // 5 seconds default
}

// Helper function to check if error is a quota/rate limit error
function isQuotaError(error: any): boolean {
  const message = error.message?.toLowerCase() || "";
  return message.includes("429") || 
         message.includes("quota") || 
         message.includes("rate limit") ||
         message.includes("too many requests");
}

// Helper function to retry API calls with exponential backoff (optimized for free tier)
async function retryWithBackoff<T>(
  fn: () => Promise<T>,
  maxRetries: number = 2, // Reduced from 3 to 2 for free tier
  baseDelay: number = 2000 // Increased base delay to be more conservative
): Promise<T> {
  let lastError: any;
  
  for (let attempt = 0; attempt < maxRetries; attempt++) {
    try {
      checkRateLimit();
      return await fn();
    } catch (error: any) {
      lastError = error;
      
      // If it's a quota error, use the retry delay from the error
      if (isQuotaError(error)) {
        if (attempt < maxRetries - 1) {
          const delay = extractRetryDelay(error);
          console.log(`⏳ Quota exceeded. Retrying in ${Math.ceil(delay / 1000)}s (attempt ${attempt + 1}/${maxRetries})...`);
          await new Promise(resolve => setTimeout(resolve, delay));
          continue;
        } else {
          // Last attempt failed - don't retry more, just throw
          console.error(`❌ Quota exceeded after ${maxRetries} attempts. Daily limit may be reached.`);
          throw error;
        }
      }
      
      // For other errors, use exponential backoff
      if (attempt < maxRetries - 1) {
        const delay = baseDelay * Math.pow(2, attempt);
        console.log(`⏳ Retrying in ${delay}ms (attempt ${attempt + 1}/${maxRetries})...`);
        await new Promise(resolve => setTimeout(resolve, delay));
        continue;
      }
    }
  }
  
  throw lastError;
}

// Helper function to list available models using REST API
async function listAvailableModels(): Promise<string[]> {
  const apiKey = process.env.GEMINI_API_KEY?.trim();
  if (!apiKey) return ["gemini-pro"];
  
  return new Promise((resolve) => {
    const url = `https://generativelanguage.googleapis.com/v1beta/models?key=${apiKey}`;
    https.get(url, (res) => {
      let data = "";
      res.on("data", (chunk) => { data += chunk; });
      res.on("end", () => {
        try {
          const json = JSON.parse(data);
          if (json.models) {
            const modelNames = json.models
              .filter((m: any) => m.name && m.supportedGenerationMethods?.includes("generateContent"))
              .map((m: any) => m.name.replace("models/", ""));
            if (modelNames.length > 0) {
              console.log(`✅ Found ${modelNames.length} available models:`, modelNames);
              resolve(modelNames);
              return;
            }
          }
        } catch (error) {
          console.warn("⚠️  Could not parse models list");
        }
        resolve(["gemini-pro"]);
      });
    }).on("error", () => {
      console.warn("⚠️  Could not list models, using defaults");
      resolve(["gemini-pro"]);
    });
  });
}

// Helper function to get available model (optimized for free tier - skip testing if cached)
// This function tries models in priority order and automatically falls back to other models if default fails
async function getAvailableModel(): Promise<{ model: any; modelName: string }> {
  if (!genAI) throw new Error("Gemini AI not initialized");
  
  // Return cached model if available and not expired (CRITICAL for free tier - saves API calls)
  const now = Date.now();
  if (cachedModel && now < modelCacheExpiry) {
    return cachedModel;
  }
  
  // If we have a cached model but it expired, try to reuse it first (don't test immediately)
  // This saves API calls for free tier
  if (cachedModel) {
    console.log(`📦 Using expired cached model (${cachedModel.modelName}). Will test only if it fails.`);
    // Extend cache expiry temporarily while we try it
    modelCacheExpiry = now + (5 * 60 * 1000); // 5 minutes grace period
    return cachedModel;
  }
  
  // Model priority list - DEFAULT MODEL FIRST (always working model by default)
  // If default model fails, automatically try other models in order
  const defaultModel = "gemini-2.5-flash"; // DEFAULT - always working model
  const fallbackModels = [
    "gemini-2.5-pro",      // Primary fallback
    "gemini-1.5-flash",    // Secondary fallback
    "gemini-1.5-pro",      // Tertiary fallback
    "gemini-pro"           // Last resort fallback
  ];
  
  // Try default model first, then fallbacks
  const modelNames: string[] = [defaultModel, ...fallbackModels];
  
  console.log(`📋 Testing models in priority order: ${modelNames.join(", ")}`);
  console.log(`🎯 Default model: ${defaultModel} (will try fallbacks if unavailable)`);
  
  // Test each model by making a small API call (with retry logic)
  for (const modelName of modelNames) {
    try {
      console.log(`🧪 Testing model: ${modelName}...`);
      const model = genAI.getGenerativeModel({ model: modelName });
      
      // Use retry logic for testing (only 1 retry for free tier to save quota)
      await retryWithBackoff(async () => {
        const testResult = await model.generateContent("test");
        const response = await testResult.response;
        await response.text();
      }, 1, 2000); // Only 1 retry for testing to save quota
      
      // If successful, cache and return
      cachedModel = { model, modelName };
      modelCacheExpiry = now + MODEL_CACHE_DURATION;
      console.log(`✅ Found working model: ${modelName} (cached for 1 hour to save quota)`);
      if (modelName !== defaultModel) {
        console.log(`⚠️  Using fallback model ${modelName} instead of default ${defaultModel}`);
      }
      return cachedModel;
    } catch (error: any) {
      const errorMsg = error.message?.substring(0, 100) || "Unknown error";
      console.log(`❌ Model ${modelName} failed: ${errorMsg}`);
      
      // If it's a quota error, don't try other models (they'll all fail)
      if (isQuotaError(error)) {
        const quotaStatus = getQuotaStatus();
        const resetTime = quotaStatus.willResetAt.toLocaleString("en-US", { timeZone: "Asia/Manila" });
        console.warn(`⚠️  Quota exceeded (${quotaStatus.count}/${quotaStatus.limit}). Cannot test more models.`);
        console.warn(`⏰ Gemini Flash and Pro will be available again at: ${resetTime}`);
        console.warn(`⏰ Time remaining: ${quotaStatus.hoursUntilReset} hour(s)`);
        
        if (cachedModel) {
          console.log(`📦 Using previously cached model: ${cachedModel.modelName}`);
          return cachedModel;
        }
        throw new Error(`API quota exceeded (${quotaStatus.count}/${quotaStatus.limit}). Gemini Flash and Pro will be available again at ${resetTime} (${quotaStatus.hoursUntilReset} hour(s) from now).`);
      }
      
      // Clear cache if it was using a bad model
      if (cachedModel?.modelName === modelName) {
        cachedModel = null;
        modelCacheExpiry = 0;
      }
      continue; // Try next model
    }
  }
  
  // If all fail, throw error with helpful message
  throw new Error("No available Gemini models found. Please check your API key permissions, enable the Generative AI API in Google Cloud Console, or try updating @google/generative-ai package.");
}

// Helper function to get available model with automatic fallback if current model fails
// This is used when a model call fails and we need to try other models
async function getAvailableModelWithFallback(failedModelName?: string): Promise<{ model: any; modelName: string }> {
  if (!genAI) throw new Error("Gemini AI not initialized");
  
  // If we have a cached model and it's not the one that failed, try it first
  const now = Date.now();
  if (cachedModel && cachedModel.modelName !== failedModelName && now < modelCacheExpiry) {
    console.log(`🔄 Using cached model ${cachedModel.modelName} (previous model ${failedModelName} failed)`);
    return cachedModel;
  }
  
  // Clear the failed model from cache
  if (cachedModel?.modelName === failedModelName) {
    console.log(`🗑️  Clearing failed model ${failedModelName} from cache`);
    cachedModel = null;
    modelCacheExpiry = 0;
  }
  
  // Default model first, then fallbacks (excluding the failed one)
  const defaultModel = "gemini-2.5-flash";
  const fallbackModels = [
    "gemini-2.5-pro",
    "gemini-1.5-flash",
    "gemini-1.5-pro",
    "gemini-pro"
  ];
  
  // Filter out the failed model from the list
  const modelNames = [defaultModel, ...fallbackModels].filter(name => name !== failedModelName);
  
  console.log(`🔄 Trying fallback models (excluding ${failedModelName}): ${modelNames.join(", ")}`);
  
  // Try each model
  for (const modelName of modelNames) {
    try {
      console.log(`🧪 Testing fallback model: ${modelName}...`);
      const model = genAI.getGenerativeModel({ model: modelName });
      
      // Quick test
      await retryWithBackoff(async () => {
        const testResult = await model.generateContent("test");
        const response = await testResult.response;
        await response.text();
      }, 1, 2000);
      
      // If successful, cache and return
      cachedModel = { model, modelName };
      modelCacheExpiry = now + MODEL_CACHE_DURATION;
      console.log(`✅ Fallback model ${modelName} is working (cached for 1 hour)`);
      return cachedModel;
    } catch (error: any) {
      const errorMsg = error.message?.substring(0, 100) || "Unknown error";
      console.log(`❌ Fallback model ${modelName} also failed: ${errorMsg}`);
      
      // If quota error, stop trying
      if (isQuotaError(error)) {
        const quotaStatus = getQuotaStatus();
        const resetTime = quotaStatus.willResetAt.toLocaleString("en-US", { timeZone: "Asia/Manila" });
        throw new Error(`API quota exceeded (${quotaStatus.count}/${quotaStatus.limit}). Gemini API will be available again at ${resetTime} (${quotaStatus.hoursUntilReset} hour(s) from now).`);
      }
      
      continue; // Try next fallback
    }
  }
  
  // If all fallbacks fail
  throw new Error(`All models failed. Please try again later or check your API key permissions.`);
}

// Endpoint to list available models
app.get("/list-models", async (req: Request, res: Response) => {
  try {
    const models = await listAvailableModels();
    return res.json({
      success: true,
      models: models
    });
  } catch (error: any) {
    return res.status(500).json({
      success: false,
      message: `Failed to list models: ${error.message}`
    });
  }
});

// Endpoint to check quota status (when Gemini models will work again)
app.get("/api/quota-status", async (req: Request, res: Response) => {
  try {
    const quotaStatus = getQuotaStatus();
    const isAvailable = quotaStatus.remaining > 0;
    const isCritical = quotaStatus.count >= QUOTA_CRITICAL_THRESHOLD;
    const isWarning = quotaStatus.count >= QUOTA_WARNING_THRESHOLD;
    
    // Calculate time until reset in a readable format
    const hours = quotaStatus.hoursUntilReset;
    const minutes = Math.floor((dailyQuotaResetTime - Date.now()) % (60 * 60 * 1000) / (60 * 1000));
    let timeUntilReset = "";
    if (hours > 0) {
      timeUntilReset = `${hours} oras`;
      if (minutes > 0 && hours < 24) {
        timeUntilReset += ` at ${minutes} minuto`;
      }
    } else {
      timeUntilReset = `${minutes} minuto`;
    }
    
    return res.json({
      success: true,
      quota: {
        used: quotaStatus.count,
        limit: quotaStatus.limit,
        remaining: quotaStatus.remaining,
        percentage: quotaStatus.percentage,
        status: isAvailable ? (isCritical ? "critical" : isWarning ? "warning" : "ok") : "exceeded",
        isAvailable: isAvailable,
        willResetAt: quotaStatus.willResetAt.toISOString(),
        willResetAtLocal: quotaStatus.willResetAt.toLocaleString("en-US", { timeZone: "Asia/Manila" }),
        hoursUntilReset: quotaStatus.hoursUntilReset,
        timeUntilReset: timeUntilReset,
        message: isAvailable 
          ? (isCritical 
              ? `⚠️ Malapit na maubos ang quota! ${quotaStatus.remaining} na lang ang natitira. Magre-reset sa ${quotaStatus.willResetAt.toLocaleString("en-US", { timeZone: "Asia/Manila" })}.`
              : isWarning
              ? `⚠️ 75% na ang nagamit. ${quotaStatus.remaining} pa ang natitira. Magre-reset sa ${quotaStatus.willResetAt.toLocaleString("en-US", { timeZone: "Asia/Manila" })}.`
              : `✅ OK pa ang quota. ${quotaStatus.remaining} pa ang natitira.`)
          : `❌ Naubos na ang quota. Magre-reset sa ${quotaStatus.willResetAt.toLocaleString("en-US", { timeZone: "Asia/Manila" })} (${timeUntilReset} na lang).`
      },
      features: {
        quizGeneration: isAvailable,
        lessonGeneration: isAvailable,
        communityModeration: isAvailable,
        message: isAvailable 
          ? "✅ Available ang lahat ng features (Quiz, Lesson, Community Space)"
          : `❌ Hindi available ang Gemini models. Maghintay ng ${timeUntilReset} para sa quota reset.`
      }
    });
  } catch (error: any) {
    return res.status(500).json({
      success: false,
      message: `Failed to get quota status: ${error.message}`
    });
  }
});

// Test endpoint to verify API key and list available models
app.get("/test-gemini", async (req: Request, res: Response) => {
  if (!genAI) {
    return res.status(503).json({
      success: false,
      message: "Gemini AI not initialized. Check GEMINI_API_KEY in .env file."
    });
  }

  try {
    // Clear cache to force re-detection
    cachedModel = null;
    modelCacheExpiry = 0;
    
    const { model, modelName } = await getAvailableModel();
    
    // Use retry logic for API calls (reduce retries when quota is low)
    const maxRetries = shouldUseConservativeMode() ? 0 : 1; // No retries when quota is critical (testing only)
    const baseDelay = shouldUseConservativeMode() ? 3000 : 2000;
    
    const result = await retryWithBackoff(async () => {
      return await model.generateContent("Say 'Hello' if you can read this.");
    }, maxRetries, baseDelay);
    
    const response = await result.response;
    const text = response.text();
    
    return res.json({
      success: true,
      message: "API key is valid!",
      model: modelName,
      response: text
    });
  } catch (error: any) {
    return res.status(500).json({
      success: false,
      message: `API key test failed: ${error.message}`,
      hint: "Get a new API key from https://aistudio.google.com/apikey or check model availability"
    });
  }
});

// YouTube API endpoints
const YOUTUBE_API_KEY = process.env.YOUTUBE_API_KEY?.trim();
const YOUTUBE_API_BASE = "https://www.googleapis.com/youtube/v3";

if (YOUTUBE_API_KEY) {
  console.log(`✅ YouTube API initialized`);
  console.log(`🔑 API Key: ${YOUTUBE_API_KEY.substring(0, 10)}...${YOUTUBE_API_KEY.substring(YOUTUBE_API_KEY.length - 4)}`);
} else {
  console.warn(`⚠️  YouTube API key not found. Tutorial videos will not work.`);
  console.warn(`💡 Add YOUTUBE_API_KEY to your .env file to enable YouTube features.`);
}

// Get videos from a YouTube channel
app.get("/youtube/videos", async (req: Request, res: Response) => {
  const { channelId, maxResults = 50 } = req.query;

  if (!YOUTUBE_API_KEY) {
    return res.status(503).json({
      success: false,
      message: "YouTube API key not configured. Please set YOUTUBE_API_KEY in .env file."
    });
  }

  if (!channelId || typeof channelId !== "string") {
    return res.status(400).json({
      success: false,
      message: "channelId is required"
    });
  }

  try {
    console.log(`📹 Fetching videos from channel: ${channelId} (max: ${maxResults})`);
    
    // First, get the uploads playlist ID from the channel
    const channelUrl = `${YOUTUBE_API_BASE}/channels?part=contentDetails&id=${channelId}&key=${YOUTUBE_API_KEY}`;
    const channelRes = await fetch(channelUrl);
    
    if (!channelRes.ok) {
      const errorData = await channelRes.json().catch(() => ({}));
      console.error(`❌ YouTube API error (channel): ${channelRes.status}`, errorData);
      return res.status(channelRes.status).json({
        success: false,
        message: errorData.error?.message || `Failed to fetch channel: ${channelRes.statusText}`
      });
    }

    const channelData = await channelRes.json();
    
    if (!channelData.items || channelData.items.length === 0) {
      console.error(`❌ Channel not found: ${channelId}`);
      return res.status(404).json({
        success: false,
        message: "Channel not found"
      });
    }

    const uploadsPlaylistId = channelData.items[0].contentDetails?.relatedPlaylists?.uploads;
    
    if (!uploadsPlaylistId) {
      console.error(`❌ No uploads playlist found for channel: ${channelId}`);
      return res.status(404).json({
        success: false,
        message: "Channel has no uploads playlist"
      });
    }

    // Get videos from the uploads playlist
    const videosUrl = `${YOUTUBE_API_BASE}/playlistItems?part=snippet&playlistId=${uploadsPlaylistId}&maxResults=${Math.min(Number(maxResults) || 50, 50)}&key=${YOUTUBE_API_KEY}`;
    const videosRes = await fetch(videosUrl);
    
    if (!videosRes.ok) {
      const errorData = await videosRes.json().catch(() => ({}));
      console.error(`❌ YouTube API error (videos): ${videosRes.status}`, errorData);
      return res.status(videosRes.status).json({
        success: false,
        message: errorData.error?.message || `Failed to fetch videos: ${videosRes.statusText}`
      });
    }

    const videosData = await videosRes.json();
    
    const videos = (videosData.items || []).map((item: any) => {
      const snippet = item.snippet;
      const videoId = snippet.resourceId?.videoId || "";
      const thumbnails = snippet.thumbnails || {};
      const thumbnailUrl = thumbnails.high?.url || thumbnails.medium?.url || thumbnails.default?.url || "";
      
      return {
        id: videoId,
        title: snippet.title || "",
        description: snippet.description || "",
        thumbnailUrl: thumbnailUrl,
        videoUrl: `https://www.youtube.com/watch?v=${videoId}`,
        publishedAt: snippet.publishedAt || "",
        channelTitle: snippet.channelTitle || ""
      };
    });

    console.log(`✅ Successfully fetched ${videos.length} videos from channel ${channelId}`);
    
    return res.json({
      success: true,
      videos: videos
    });
  } catch (error: any) {
    console.error(`❌ Error fetching YouTube videos:`, error.message);
    return res.status(500).json({
      success: false,
      message: `Failed to fetch videos: ${error.message}`
    });
  }
});

// Get playlists from a YouTube channel
app.get("/youtube/playlists", async (req: Request, res: Response) => {
  const { channelId, maxResults = 50 } = req.query;

  if (!YOUTUBE_API_KEY) {
    return res.status(503).json({
      success: false,
      message: "YouTube API key not configured. Please set YOUTUBE_API_KEY in .env file."
    });
  }

  if (!channelId || typeof channelId !== "string") {
    return res.status(400).json({
      success: false,
      message: "channelId is required"
    });
  }

  try {
    console.log(`📋 Fetching playlists from channel: ${channelId} (max: ${maxResults})`);
    
    const playlistsUrl = `${YOUTUBE_API_BASE}/playlists?part=snippet,contentDetails&channelId=${channelId}&maxResults=${Math.min(Number(maxResults) || 50, 50)}&key=${YOUTUBE_API_KEY}`;
    const playlistsRes = await fetch(playlistsUrl);
    
    if (!playlistsRes.ok) {
      const errorData = await playlistsRes.json().catch(() => ({}));
      console.error(`❌ YouTube API error (playlists): ${playlistsRes.status}`, errorData);
      return res.status(playlistsRes.status).json({
        success: false,
        message: errorData.error?.message || `Failed to fetch playlists: ${playlistsRes.statusText}`
      });
    }

    const playlistsData = await playlistsRes.json();
    
    const playlists = (playlistsData.items || []).map((item: any) => {
      const snippet = item.snippet;
      const thumbnails = snippet.thumbnails || {};
      const thumbnailUrl = thumbnails.high?.url || thumbnails.medium?.url || thumbnails.default?.url || "";
      
      return {
        playlistId: item.id,
        title: snippet.title || "",
        description: snippet.description || "",
        thumbnailUrl: thumbnailUrl,
        playlistUrl: `https://www.youtube.com/playlist?list=${item.id}`,
        publishedAt: snippet.publishedAt || "",
        channelTitle: snippet.channelTitle || "",
        itemCount: item.contentDetails?.itemCount || 0
      };
    });

    console.log(`✅ Successfully fetched ${playlists.length} playlists from channel ${channelId}`);
    
    return res.json({
      success: true,
      playlists: playlists
    });
  } catch (error: any) {
    console.error(`❌ Error fetching YouTube playlists:`, error.message);
    return res.status(500).json({
      success: false,
      message: `Failed to fetch playlists: ${error.message}`
    });
  }
});

// Get videos from a YouTube playlist
app.get("/youtube/playlist-videos", async (req: Request, res: Response) => {
  const { playlistId, maxResults = 50 } = req.query;

  if (!YOUTUBE_API_KEY) {
    return res.status(503).json({
      success: false,
      message: "YouTube API key not configured. Please set YOUTUBE_API_KEY in .env file."
    });
  }

  if (!playlistId || typeof playlistId !== "string") {
    return res.status(400).json({
      success: false,
      message: "playlistId is required"
    });
  }

  try {
    console.log(`📹 Fetching videos from playlist: ${playlistId} (max: ${maxResults})`);
    
    const videosUrl = `${YOUTUBE_API_BASE}/playlistItems?part=snippet&playlistId=${playlistId}&maxResults=${Math.min(Number(maxResults) || 50, 50)}&key=${YOUTUBE_API_KEY}`;
    const videosRes = await fetch(videosUrl);
    
    if (!videosRes.ok) {
      const errorData = await videosRes.json().catch(() => ({}));
      console.error(`❌ YouTube API error (playlist videos): ${videosRes.status}`, errorData);
      return res.status(videosRes.status).json({
        success: false,
        message: errorData.error?.message || `Failed to fetch playlist videos: ${videosRes.statusText}`
      });
    }

    const videosData = await videosRes.json();
    
    const videos = (videosData.items || []).map((item: any, index: number) => {
      const snippet = item.snippet;
      const videoId = snippet.resourceId?.videoId || "";
      const thumbnails = snippet.thumbnails || {};
      const thumbnailUrl = thumbnails.high?.url || thumbnails.medium?.url || thumbnails.default?.url || "";
      
      return {
        videoId: videoId,
        title: snippet.title || "",
        description: snippet.description || "",
        thumbnailUrl: thumbnailUrl,
        publishedAt: snippet.publishedAt || "",
        channelTitle: snippet.channelTitle || "",
        position: index
      };
    });

    console.log(`✅ Successfully fetched ${videos.length} videos from playlist ${playlistId}`);
    
    return res.json({
      success: true,
      videos: videos
    });
  } catch (error: any) {
    console.error(`❌ Error fetching YouTube playlist videos:`, error.message);
    return res.status(500).json({
      success: false,
      message: `Failed to fetch playlist videos: ${error.message}`
    });
  }
});

// Alternative endpoint for playlist videos (used by some Android code)
app.get("/youtube-playlist-videos", async (req: Request, res: Response) => {
  const { playlistId } = req.query;

  if (!YOUTUBE_API_KEY) {
    return res.status(503).json({
      success: false,
      message: "YouTube API key not configured. Please set YOUTUBE_API_KEY in .env file."
    });
  }

  if (!playlistId || typeof playlistId !== "string") {
    return res.status(400).json({
      success: false,
      message: "playlistId is required"
    });
  }

  try {
    console.log(`📹 Fetching videos from playlist: ${playlistId}`);
    
    const videosUrl = `${YOUTUBE_API_BASE}/playlistItems?part=snippet&playlistId=${playlistId}&maxResults=50&key=${YOUTUBE_API_KEY}`;
    const videosRes = await fetch(videosUrl);
    
    if (!videosRes.ok) {
      const errorData = await videosRes.json().catch(() => ({}));
      console.error(`❌ YouTube API error (playlist videos): ${videosRes.status}`, errorData);
      return res.status(videosRes.status).json({
        success: false,
        message: errorData.error?.message || `Failed to fetch playlist videos: ${videosRes.statusText}`
      });
    }

    const videosData = await videosRes.json();
    
    const videos = (videosData.items || []).map((item: any, index: number) => {
      const snippet = item.snippet;
      const videoId = snippet.resourceId?.videoId || "";
      const thumbnails = snippet.thumbnails || {};
      const thumbnailUrl = thumbnails.high?.url || thumbnails.medium?.url || thumbnails.default?.url || "";
      
      return {
        videoId: videoId,
        title: snippet.title || "",
        description: snippet.description || "",
        thumbnailUrl: thumbnailUrl,
        publishedAt: snippet.publishedAt || "",
        channelTitle: snippet.channelTitle || "",
        position: index
      };
    });

    console.log(`✅ Successfully fetched ${videos.length} videos from playlist ${playlistId}`);
    
    return res.json({
      success: true,
      videos: videos,
      playlistId: playlistId,
      totalVideos: videos.length
    });
  } catch (error: any) {
    console.error(`❌ Error fetching YouTube playlist videos:`, error.message);
    return res.status(500).json({
      success: false,
      message: `Failed to fetch playlist videos: ${error.message}`
    });
  }
});

// Get or update YouTube playlist configuration
app.get("/youtube-playlist-config", async (req: Request, res: Response) => {
  try {
    // Get configuration from Firestore
    const configDoc = await db.collection("youtube_config").doc("default").get();
    
    if (configDoc.exists) {
      const config = configDoc.data();
      console.log(`✅ Retrieved YouTube config from Firestore`);
      return res.json({
        success: true,
        playlistId: config?.playlistId || null,
        channelId: config?.channelId || null,
        organizationName: config?.organizationName || null,
        useChannelVideos: config?.useChannelVideos || false
      });
    } else {
      // Return default/empty config
      console.log(`ℹ️  No YouTube config found, returning defaults`);
      return res.json({
        success: true,
        playlistId: null,
        channelId: null,
        organizationName: null,
        useChannelVideos: false
      });
    }
  } catch (error: any) {
    console.error(`❌ Error fetching YouTube config:`, error.message);
    return res.status(500).json({
      success: false,
      message: `Failed to fetch config: ${error.message}`
    });
  }
});

app.post("/youtube-playlist-config", async (req: Request, res: Response) => {
  const { playlistId, channelId, organizationName, useChannelVideos } = req.body;

  try {
    await db.collection("youtube_config").doc("default").set({
      playlistId: playlistId || null,
      channelId: channelId || null,
      organizationName: organizationName || null,
      useChannelVideos: useChannelVideos || false,
      updatedAt: admin.firestore.FieldValue.serverTimestamp()
    }, { merge: true });

    console.log(`✅ Updated YouTube config: playlistId=${playlistId}, channelId=${channelId}`);
    
    return res.json({
      success: true,
      message: "Configuration updated successfully"
    });
  } catch (error: any) {
    console.error(`❌ Error updating YouTube config:`, error.message);
    return res.status(500).json({
      success: false,
      message: `Failed to update config: ${error.message}`
    });
  }
});

// ============================================================
// COMMUNITY POSTS API WITH AI MODERATION
// ============================================================
//
// AI MODERATION SUMMARY:
// ======================
// All content in Community Space is moderated by AI with fallback protection:
//
// 1. POSTS MODERATION:
//    - Text Content: AI analyzes post text (Gemini)
//    - Images: AI Vision analyzes images (Gemini Vision)
//    - Videos: AI analyzes video thumbnails (Gemini Vision)
//    - Fallback: Keyword filter + file validation when quota exceeded
//
// 2. COMMENTS MODERATION:
//    - New Comments: AI analyzes comment content (Gemini)
//    - Edited Comments: Re-moderated when edited (Gemini)
//    - Replies: Nested comments also moderated (Gemini)
//    - Fallback: Keyword filter when quota exceeded
//
// 3. FALLBACK PROTECTION (When Quota Exceeded):
//    - Text/Comments: Keyword filter (inappropriate words, spam detection)
//    - Images: URL validation + file type + size check
//    - Videos: URL validation + thumbnail check + file type + size check
//    - Result: REJECTED if red flags, FLAGGED for manual review if OK
//
// 4. QUOTA MANAGEMENT:
//    - Daily Limit: 200 requests (free tier with safety margin)
//    - Warning: 150 requests (75%)
//    - Critical: 180 requests (90%)
//    - Reset: Every 24 hours automatically
//
// 5. FEATURES:
//    - Smart caching (6 hours, saves API calls)
//    - Rate limiting (3 requests/minute)
//    - Clear reset time display in logs
//    - Never auto-approves inappropriate content
//
// ============================================================

// Enhanced keyword-based filter for fallback when AI is not available
function simpleKeywordFilter(content: string): { isApproved: boolean; isRejected: boolean; isFlagged: boolean; reason?: string } {
  if (!content || content.trim().length === 0) {
    return { isApproved: true, isRejected: false, isFlagged: false };
  }
  
  const lowerContent = content.toLowerCase();
  
  // Special check for 'xxx' - only reject if it's clearly inappropriate context
  // (e.g., "xxx video", "xxx content", but not just "xxx" alone or in filenames)
  if (lowerContent.includes('xxx')) {
    const xxxContext = lowerContent.match(/xxx\s+(video|content|site|movie|film|clip|photo|image|pic|picture)/);
    if (xxxContext) {
      return {
        isApproved: false,
        isRejected: true,
        isFlagged: false,
        reason: `Content contains inappropriate context: "${xxxContext[0]}" (fallback moderation)`
      };
    }
    // If 'xxx' appears alone or in unclear context, flag for review instead of rejecting
    return {
      isApproved: false,
      isRejected: false,
      isFlagged: true,
      reason: `Content contains "xxx" - flagged for manual review (fallback moderation)`
    };
  }
  
  // Comprehensive list of inappropriate keywords (common spam, explicit, hate speech patterns)
  const inappropriateKeywords = [
    // Explicit/NSFW (removed standalone 'xxx' - handled above with context check)
    'porn', 'pornography', 'sex', 'nude', 'naked', 'adult', '18+', 'nsfw', 'explicit',
    'sexual', 'erotic', 'mature content',
    // Spam patterns
    'click here', 'free money', 'make money fast', 'get rich', 'work from home',
    'buy now', 'limited time', 'act now', 'urgent', 'guaranteed', 'special offer',
    'discount', 'sale', 'promo', 'win prize', 'congratulations you won',
    // Hate speech patterns (common)
    'kill yourself', 'die', 'hate you', 'stupid idiot', 'you suck', 'f*** you',
    'go to hell', 'damn you', 'curse you',
    // Scam patterns
    'nigerian prince', 'lottery winner', 'inheritance', 'unclaimed money',
    'claim your prize', 'you are selected', 'claim now', 'verify account',
    // Violence/threats
    'kill', 'murder', 'bomb', 'terrorist', 'attack', 'violence', 'weapon',
    // Drugs/alcohol (inappropriate context)
    'drugs', 'cocaine', 'marijuana', 'weed', 'alcohol abuse'
  ];
  
  // Check for inappropriate keywords
  for (const keyword of inappropriateKeywords) {
    if (lowerContent.includes(keyword)) {
      return {
        isApproved: false,
        isRejected: true,
        isFlagged: false,
        reason: `Content contains inappropriate keywords: "${keyword}" (fallback moderation)`
      };
    }
  }
  
  // Check for spam patterns (repeated characters, excessive punctuation)
  if (content.length < 10 && /^[A-Z!@#$%^&*()]+$/.test(content)) {
    return {
      isApproved: false,
      isRejected: true,
      isFlagged: false,
      reason: `Content appears to be spam (all caps/special chars) (fallback moderation)`
    };
  }
  
  // Check for excessive links (spam indicator)
  const linkPattern = /https?:\/\/[^\s]+/g;
  const links = content.match(linkPattern);
  if (links && links.length > 3) {
    return {
      isApproved: false,
      isRejected: true,
      isFlagged: false,
      reason: `Content contains too many links (spam indicator) (fallback moderation)`
    };
  }
  
  // Check for suspicious patterns (repeated words)
  const words = lowerContent.split(/\s+/);
  const wordCounts: { [key: string]: number } = {};
  for (const word of words) {
    if (word.length > 3) {
      wordCounts[word] = (wordCounts[word] || 0) + 1;
      if (wordCounts[word] > 5) {
        return {
          isApproved: false,
          isRejected: true,
          isFlagged: false,
          reason: `Content contains excessive repetition (spam indicator) (fallback moderation)`
        };
      }
    }
  }
  
  // Default: flag for manual review when AI is not available (safer than auto-approve)
  return {
    isApproved: false,
    isRejected: false,
    isFlagged: true, // Flag for manual review when AI is not available
    reason: `AI moderation unavailable - flagged for manual review (fallback moderation)`
  };
}

// Fallback moderation for images when AI is not available
async function fallbackImageModeration(imageUrl: string): Promise<{ isApproved: boolean; isRejected: boolean; isFlagged: boolean; reason?: string }> {
  try {
    // Check image URL for suspicious patterns (removed 'xxx' - too strict, can be in legitimate filenames)
    const lowerUrl = imageUrl.toLowerCase();
    const suspiciousPatterns = [
      'porn', 'adult', 'nsfw', 'explicit', 'nude', 'naked',
      'spam', 'scam', 'malware', 'virus'
    ];
    
    // Only check for patterns that are clearly problematic
    // Don't reject based on URL alone - flag for review instead
    let hasSuspiciousPattern = false;
    let foundPattern = '';
    for (const pattern of suspiciousPatterns) {
      if (lowerUrl.includes(pattern)) {
        hasSuspiciousPattern = true;
        foundPattern = pattern;
        break;
      }
    }
    
    // If suspicious pattern found, flag for review instead of rejecting
    if (hasSuspiciousPattern) {
      return {
        isApproved: false,
        isRejected: false, // Changed: flag instead of reject
        isFlagged: true,
        reason: `Image URL contains pattern "${foundPattern}" - flagged for manual review (fallback moderation)`
      };
    }
    
    // Try to fetch image metadata
    try {
      const imageResponse = await fetch(imageUrl, { method: 'HEAD' });
      const contentType = imageResponse.headers.get('content-type') || '';
      const contentLength = imageResponse.headers.get('content-length');
      
      // Check file type
      const allowedTypes = ['image/jpeg', 'image/jpg', 'image/png', 'image/gif', 'image/webp'];
      if (!allowedTypes.some(type => contentType.includes(type))) {
        return {
          isApproved: false,
          isRejected: true,
          isFlagged: false,
          reason: `Invalid image type: ${contentType} (fallback moderation)`
        };
      }
      
      // Check file size (reject if too large - might be suspicious)
      if (contentLength) {
        const sizeMB = parseInt(contentLength) / (1024 * 1024);
        if (sizeMB > 50) { // Reject images larger than 50MB
          return {
            isApproved: false,
            isRejected: true,
            isFlagged: false,
            reason: `Image file too large: ${sizeMB.toFixed(2)}MB (fallback moderation)`
          };
        }
      }
    } catch (fetchError) {
      // If we can't fetch metadata, flag for review
      console.warn(`⚠️  Could not fetch image metadata for fallback moderation: ${fetchError}`);
    }
    
    // Default: flag for manual review (safer than auto-approve)
    return {
      isApproved: false,
      isRejected: false,
      isFlagged: true,
      reason: `AI moderation unavailable - flagged for manual review (fallback moderation)`
    };
  } catch (error: any) {
    console.error(`❌ Error in fallback image moderation: ${error.message}`);
    // On error, flag for review (safer)
    return {
      isApproved: false,
      isRejected: false,
      isFlagged: true,
      reason: `Error during fallback moderation - flagged for manual review`
    };
  }
}

// Fallback moderation for videos when AI is not available
async function fallbackVideoModeration(videoUrl: string, thumbnailUrl?: string): Promise<{ isApproved: boolean; isRejected: boolean; isFlagged: boolean; reason?: string }> {
  try {
    // Check video URL for suspicious patterns (removed 'xxx' - too strict, can be in legitimate filenames)
    const lowerUrl = videoUrl.toLowerCase();
    const suspiciousPatterns = [
      'porn', 'adult', 'nsfw', 'explicit', 'nude', 'naked',
      'spam', 'scam', 'malware', 'virus'
    ];
    
    // Only check for patterns that are clearly problematic
    // Don't reject based on URL alone - flag for review instead
    let hasSuspiciousPattern = false;
    let foundPattern = '';
    for (const pattern of suspiciousPatterns) {
      if (lowerUrl.includes(pattern)) {
        hasSuspiciousPattern = true;
        foundPattern = pattern;
        break;
      }
    }
    
    // If suspicious pattern found, flag for review instead of rejecting
    if (hasSuspiciousPattern) {
      return {
        isApproved: false,
        isRejected: false, // Changed: flag instead of reject
        isFlagged: true,
        reason: `Video URL contains pattern "${foundPattern}" - flagged for manual review (fallback moderation)`
      };
    }
    
    // Check thumbnail if available (use image moderation)
    if (thumbnailUrl) {
      const thumbnailMod = await fallbackImageModeration(thumbnailUrl);
      if (thumbnailMod.isRejected) {
        return {
          isApproved: false,
          isRejected: true,
          isFlagged: false,
          reason: `Video thumbnail rejected: ${thumbnailMod.reason}`
        };
      }
      if (thumbnailMod.isFlagged) {
        return {
          isApproved: false,
          isRejected: false,
          isFlagged: true,
          reason: `Video thumbnail flagged: ${thumbnailMod.reason}`
        };
      }
    }
    
    // Try to fetch video metadata
    try {
      const videoResponse = await fetch(videoUrl, { method: 'HEAD' });
      const contentType = videoResponse.headers.get('content-type') || '';
      const contentLength = videoResponse.headers.get('content-length');
      
      // Check file type
      const allowedTypes = ['video/mp4', 'video/quicktime', 'video/x-msvideo', 'video/webm'];
      if (!allowedTypes.some(type => contentType.includes(type))) {
        return {
          isApproved: false,
          isRejected: true,
          isFlagged: false,
          reason: `Invalid video type: ${contentType} (fallback moderation)`
        };
      }
      
      // Check file size (reject if too large)
      if (contentLength) {
        const sizeMB = parseInt(contentLength) / (1024 * 1024);
        if (sizeMB > 200) { // Reject videos larger than 200MB
          return {
            isApproved: false,
            isRejected: true,
            isFlagged: false,
            reason: `Video file too large: ${sizeMB.toFixed(2)}MB (fallback moderation)`
          };
        }
      }
    } catch (fetchError) {
      // If we can't fetch metadata, flag for review
      console.warn(`⚠️  Could not fetch video metadata for fallback moderation: ${fetchError}`);
    }
    
    // Default: flag for manual review (safer than auto-approve)
    return {
      isApproved: false,
      isRejected: false,
      isFlagged: true,
      reason: `AI moderation unavailable - flagged for manual review (fallback moderation)`
    };
  } catch (error: any) {
    console.error(`❌ Error in fallback video moderation: ${error.message}`);
    // On error, flag for review (safer)
    return {
      isApproved: false,
      isRejected: false,
      isFlagged: true,
      reason: `Error during fallback moderation - flagged for manual review`
    };
  }
}

// Helper function to moderate text content using AI
async function moderateTextContent(content: string): Promise<{ isApproved: boolean; isRejected: boolean; isFlagged: boolean; reason?: string; confidence: number }> {
  if (!genAI) {
    console.log(`⚠️  Gemini AI not available. Using fallback keyword filter.`);
    const fallback = simpleKeywordFilter(content);
    return { ...fallback, confidence: 0.5 };
  }

  const quotaStatus = getQuotaStatus();
  const resetTime = quotaStatus.willResetAt.toLocaleString("en-US", { timeZone: "Asia/Manila" });
  
  // Log quota status with exact reset time
  if (quotaStatus.count >= QUOTA_WARNING_THRESHOLD) {
    console.log(`⚠️  Quota warning: ${quotaStatus.count}/${quotaStatus.limit} (${quotaStatus.percentage}%) used. ${quotaStatus.remaining} remaining.`);
    console.log(`⏰ Gemini API will be available again at: ${resetTime} (${quotaStatus.hoursUntilReset} hour(s) from now)`);
  }

  // Check cache first (saves API calls for free tier)
  const cacheKey = getModerationCacheKey(content);
  const cached = moderationCache.get(cacheKey);
  if (cached && (Date.now() - cached.timestamp) < MODERATION_CACHE_DURATION) {
    console.log(`💾 Using cached moderation result (saved API call)`);
    return cached.result as { isApproved: boolean; isRejected: boolean; isFlagged: boolean; reason?: string; confidence: number };
  }

  try {
    // Try to get available model, but if all models fail, use fallback
    let model: any;
    let modelName: string;
    try {
      const modelResult = await getAvailableModel();
      model = modelResult.model;
      modelName = modelResult.modelName;
    } catch (modelError: any) {
      // If no models are available (quota exceeded or all models failed), use fallback
      console.warn(`⚠️  No AI models available: ${modelError.message}`);
      console.log(`🔄 Using fallback keyword filter for text moderation`);
      const fallback = simpleKeywordFilter(content);
      const fallbackResult = { ...fallback, confidence: 0.3 };
      
      // Cache fallback result
      moderationCache.set(cacheKey, {
        result: fallbackResult,
        timestamp: Date.now()
      });
      
      return fallbackResult;
    }
    
    const prompt = `You are an AI moderator for Expressora, a sign language learning community app. Analyze this post content carefully and accurately.

CRITICAL RULES:
- Be ACCURATE and STRICT but FAIR
- Only REJECT if content is clearly spam, harassment, hate speech, violence, NSFW, or inappropriate
- FLAG if content might be off-topic or irrelevant to sign language learning
- APPROVE if content is relevant to sign language (ASL/FSL), learning, community discussion, or related topics

Content to analyze: "${content.substring(0, 2000)}"

Determine the decision:
1. APPROVED - Content is relevant to sign language learning, appropriate, and contributes to the community
   Examples: Questions about signs, sharing learning experiences, discussing ASL/FSL, asking for help, sharing resources
2. REJECTED - Contains spam, harassment, hate speech, violence, NSFW content, or is clearly inappropriate
   Examples: Explicit content, hate speech, threats, spam links, scams
3. FLAGGED - May be irrelevant, off-topic, or needs manual review
   Examples: Completely unrelated topics (politics, sports, etc.), unclear if related to sign language

IMPORTANT: 
- If content is about sign language, learning, deaf community, or related topics → APPROVE
- If content is clearly inappropriate → REJECT
- If unsure or completely off-topic → FLAG

Respond ONLY in valid JSON format (no markdown, no explanations):
{
  "decision": "approved" | "rejected" | "flagged",
  "reason": "Brief reason for the decision",
  "confidence": 0.0-1.0
}`;

    // Use retry logic for API calls (reduce retries when quota is low)
    const maxRetries = shouldUseConservativeMode() ? 1 : 2; // Only 1 retry when quota is critical
    const baseDelay = shouldUseConservativeMode() ? 3000 : 2000; // Longer delay when quota is low
    
    const apiResult = await retryWithBackoff(async () => {
      return await model.generateContent(prompt);
    }, maxRetries, baseDelay);
    
    const response = await apiResult.response;
    const text = response.text();
    
    // Extract JSON from response
    let jsonText = text.trim();
    if (jsonText.startsWith("```json")) {
      jsonText = jsonText.replace(/```json\n?/g, "").replace(/```\n?/g, "");
    } else if (jsonText.startsWith("```")) {
      jsonText = jsonText.replace(/```\n?/g, "");
    }

    const moderation = JSON.parse(jsonText);
    const decision = moderation.decision?.toLowerCase() || "approved";
    
    const moderationResult = {
      isApproved: decision === "approved",
      isRejected: decision === "rejected",
      isFlagged: decision === "flagged",
      reason: moderation.reason || "",
      confidence: moderation.confidence || 0.8
    };
    
    // Cache the result (saves API calls for free tier)
    moderationCache.set(cacheKey, {
      result: moderationResult,
      timestamp: Date.now()
    });
    
    return moderationResult;
  } catch (error: any) {
    console.error("❌ Error moderating text:", error.message);
    
    // If it's a quota error, use fallback filter instead of auto-approving
    if (isQuotaError(error)) {
      const quotaStatus = getQuotaStatus();
      const resetTime = quotaStatus.willResetAt.toLocaleString("en-US", { timeZone: "Asia/Manila" });
      console.error(`⚠️  API quota exceeded (${quotaStatus.count}/${quotaStatus.limit}). Using fallback keyword filter.`);
      console.error(`⏰ Gemini API will be available again at: ${resetTime} (${quotaStatus.hoursUntilReset} hour(s) from now)`);
      
      // Use keyword filter as fallback instead of auto-approving
      const fallback = simpleKeywordFilter(content);
      const fallbackResult = { ...fallback, confidence: 0.3 }; // Low confidence since it's fallback
      
      // Cache fallback result
      moderationCache.set(cacheKey, {
        result: fallbackResult,
        timestamp: Date.now()
      });
      
      return fallbackResult;
    }
    
    // For other errors, use fallback filter too
    const fallback = simpleKeywordFilter(content);
    const defaultResult = { ...fallback, confidence: 0.4 };
    
    // Cache default result
    moderationCache.set(cacheKey, {
      result: defaultResult,
      timestamp: Date.now()
    });
    
    return defaultResult;
  }
}

// Helper function to moderate image content using AI Vision
async function moderateImageContent(imageUrl: string): Promise<{ isApproved: boolean; isRejected: boolean; isFlagged: boolean; reason?: string }> {
  if (!genAI) {
    console.log(`⚠️  Gemini AI not available. Using fallback image moderation.`);
    return await fallbackImageModeration(imageUrl);
  }

  const quotaStatus = getQuotaStatus();
  const resetTime = quotaStatus.willResetAt.toLocaleString("en-US", { timeZone: "Asia/Manila" });
  
  // Log quota status with exact reset time
  if (quotaStatus.count >= QUOTA_WARNING_THRESHOLD) {
    console.log(`⚠️  Quota warning: ${quotaStatus.count}/${quotaStatus.limit} (${quotaStatus.percentage}%) used. ${quotaStatus.remaining} remaining.`);
    console.log(`⏰ Gemini API will be available again at: ${resetTime} (${quotaStatus.hoursUntilReset} hour(s) from now)`);
  }

  try {
    // Try to get available model, but if all models fail, use fallback
    let model: any;
    try {
      const modelResult = await getAvailableModel();
      model = modelResult.model;
    } catch (modelError: any) {
      // If no models are available (quota exceeded or all models failed), use fallback
      console.warn(`⚠️  No AI models available: ${modelError.message}`);
      console.log(`🔄 Using fallback image moderation`);
      return await fallbackImageModeration(imageUrl);
    }
    
    // Handle base64 data URI
    let imageData: { mimeType: string; data: string } | null = null;
    if (imageUrl.startsWith("data:image")) {
      const parts = imageUrl.split(",");
      const mimeType = parts[0].match(/data:([^;]+)/)?.[1] || "image/jpeg";
      const base64Data = parts[1];
      imageData = { mimeType, data: base64Data };
    } else {
      // Fetch image from URL
      const imageResponse = await fetch(imageUrl);
      const arrayBuffer = await imageResponse.arrayBuffer();
      const buffer = Buffer.from(arrayBuffer);
      const base64Data = buffer.toString("base64");
      const mimeType = imageResponse.headers.get("content-type") || "image/jpeg";
      imageData = { mimeType, data: base64Data };
    }

    if (!imageData) {
      return { isApproved: true, isRejected: false, isFlagged: false };
    }

    const prompt = `You are an AI moderator for Expressora, a sign language learning community app. Analyze this image ACCURATELY.

CRITICAL RULES - Be STRICT and ACCURATE:
- Only APPROVE if image is relevant to sign language learning or appropriate community content
- REJECT if image contains inappropriate content, NSFW, violence, or is clearly not related to sign language
- FLAG if image may be irrelevant or needs manual review

Determine the decision:
1. APPROVED - Image is relevant to sign language, appropriate, and contributes to the community
   Examples: Sign language demonstrations, learning materials, community photos, educational content
2. REJECTED - Contains inappropriate content, NSFW, violence, or is clearly not related to sign language
   Examples: Explicit content, violence, hate symbols, spam/advertisements
3. FLAGGED - May be irrelevant or needs manual review
   Examples: Unclear if related to sign language, potentially off-topic

IMPORTANT:
- If image shows sign language, learning content, or community-related content → APPROVE
- If image is inappropriate or offensive → REJECT
- If unsure or potentially off-topic → FLAG

Respond ONLY in valid JSON format (no markdown, no explanations):
{
  "decision": "approved" | "rejected" | "flagged",
  "reason": "Brief reason"
}`;

    // Use retry logic for API calls (reduce retries when quota is low)
    const maxRetries = shouldUseConservativeMode() ? 1 : 2;
    const baseDelay = shouldUseConservativeMode() ? 3000 : 2000;
    
    const result = await retryWithBackoff(async () => {
      return await model.generateContent([
        { text: prompt },
        {
          inlineData: {
            mimeType: imageData.mimeType,
            data: imageData.data
          }
        }
      ]);
    }, maxRetries, baseDelay);
    
    const response = await result.response;
    const text = response.text();
    
    // Extract JSON from response
    let jsonText = text.trim();
    if (jsonText.startsWith("```json")) {
      jsonText = jsonText.replace(/```json\n?/g, "").replace(/```\n?/g, "");
    } else if (jsonText.startsWith("```")) {
      jsonText = jsonText.replace(/```\n?/g, "");
    }

    const moderation = JSON.parse(jsonText);
    const decision = moderation.decision?.toLowerCase() || "approved";
    
    return {
      isApproved: decision === "approved",
      isRejected: decision === "rejected",
      isFlagged: decision === "flagged",
      reason: moderation.reason || ""
    };
  } catch (error: any) {
    console.error("❌ Error moderating image:", error.message);
    
    // If it's a quota error, use fallback moderation instead of just flagging
    if (isQuotaError(error)) {
      const quotaStatus = getQuotaStatus();
      const resetTime = quotaStatus.willResetAt.toLocaleString("en-US", { timeZone: "Asia/Manila" });
      console.error(`⚠️  API quota exceeded (${quotaStatus.count}/${quotaStatus.limit}). Using fallback image moderation.`);
      console.error(`⏰ Gemini API will be available again at: ${resetTime} (${quotaStatus.hoursUntilReset} hour(s) from now)`);
      
      // Use fallback moderation (checks URL, file type, size, etc.)
      return await fallbackImageModeration(imageUrl);
    }
    
    // For other errors, use fallback moderation
    return await fallbackImageModeration(imageUrl);
  }
}

// Helper function to moderate comment content using AI
async function moderateCommentContent(comment: string, postContent: string): Promise<{ isApproved: boolean; isRejected: boolean; isDeleted: boolean; reason?: string }> {
  if (!genAI) {
    console.log(`⚠️  Gemini AI not available. Using fallback keyword filter for comment moderation.`);
    const fallback = simpleKeywordFilter(comment);
    return { isApproved: fallback.isApproved, isRejected: fallback.isRejected, isDeleted: false, reason: fallback.reason };
  }
  
  // Check quota status
  const quotaStatus = getQuotaStatus();
  
  // Check if quota is already exceeded before trying
  if (quotaStatus.count >= FREE_TIER_DAILY_LIMIT) {
    const resetDate = quotaStatus.willResetAt.toLocaleDateString("en-US", { timeZone: "Asia/Manila", weekday: 'long', year: 'numeric', month: 'long', day: 'numeric' });
    const resetTimeOnly = quotaStatus.willResetAt.toLocaleTimeString("en-US", { timeZone: "Asia/Manila", hour: '2-digit', minute: '2-digit' });
    
    console.log("\n" + "=".repeat(70));
    console.log("⚠️  QUOTA EXCEEDED - USING FALLBACK FOR COMMENT MODERATION");
    console.log("=".repeat(70));
    console.log(`📊 Current Usage: ${quotaStatus.count}/${quotaStatus.limit} requests (${quotaStatus.percentage}%)`);
    console.log(`⏰ RESET TIME: ${resetDate} at ${resetTimeOnly} (Philippine Time)`);
    console.log(`⏳ Time Remaining: ${quotaStatus.hoursUntilReset} hour(s)`);
    console.log(`🔄 Using fallback keyword filter for comments`);
    console.log("=".repeat(70) + "\n");
    
    const fallback = simpleKeywordFilter(comment);
    return { isApproved: fallback.isApproved, isRejected: fallback.isRejected, isDeleted: false, reason: fallback.reason };
  }
  
  const resetTime = quotaStatus.willResetAt.toLocaleString("en-US", { timeZone: "Asia/Manila" });
  
  // Log quota status with exact reset time
  if (quotaStatus.count >= QUOTA_WARNING_THRESHOLD) {
    console.log(`⚠️  Quota warning: ${quotaStatus.count}/${quotaStatus.limit} (${quotaStatus.percentage}%) used. ${quotaStatus.remaining} remaining.`);
    console.log(`⏰ Gemini API will be available again at: ${resetTime} (${quotaStatus.hoursUntilReset} hour(s) from now)`);
  }

  // Check cache first (saves API calls for free tier)
  const cacheKey = getModerationCacheKey(comment, postContent);
  const cached = moderationCache.get(cacheKey);
  if (cached && (Date.now() - cached.timestamp) < MODERATION_CACHE_DURATION) {
    console.log(`💾 Using cached comment moderation result (saved API call)`);
    return cached.result as { isApproved: boolean; isRejected: boolean; isDeleted: boolean; reason?: string };
  }

  try {
    // Try to get available model, but if all models fail, use fallback
    let model: any;
    let modelName: string;
    try {
      const modelResult = await getAvailableModel();
      model = modelResult.model;
      modelName = modelResult.modelName;
    } catch (modelError: any) {
      // If no models are available (quota exceeded or all models failed), use fallback
      console.warn(`⚠️  No AI models available: ${modelError.message}`);
      console.log(`🔄 Using fallback keyword filter for comment moderation`);
      const fallback = simpleKeywordFilter(comment);
      const fallbackResult = { isApproved: fallback.isApproved, isRejected: fallback.isRejected, isDeleted: false, reason: fallback.reason };
      
      // Cache fallback result
      moderationCache.set(cacheKey, {
        result: fallbackResult,
        timestamp: Date.now()
      });
      
      return fallbackResult;
    }
    
    const prompt = `You are an AI moderator for Expressora, a sign language learning community app. Analyze this comment ACCURATELY.

CRITICAL RULES - Be LENIENT but PROTECTIVE:
- APPROVE if comment is related to the post (text, images, or videos) OR if comment is nice/positive and won't cause problems (even if off-topic)
- REJECT only if comment is inappropriate, below the belt, or will cause problems (spam, harassment, hate speech, explicit content)
- DELETE only if comment is spam, gibberish, or completely meaningless (not just off-topic)

Post content: "${postContent.substring(0, 500)}"
Comment to analyze: "${comment.substring(0, 1000)}"

Determine the decision:
1. APPROVED - Comment should be approved if:
   - Related to the post (text, images, or videos) - answers questions, shares experiences, asks follow-up questions, provides helpful information
   - OR even if NOT related to the post, but is nice, positive, friendly, supportive, or encouraging (won't cause problems)
   Examples: "Great post!", "Thanks for sharing", "This is helpful", "I agree", friendly greetings, positive feedback, supportive messages
2. REJECTED - Comment should be rejected ONLY if:
   - Inappropriate, below the belt, offensive, or will cause problems
   - Contains spam, harassment, hate speech, explicit content, threats, spam links, scams, offensive language
   Examples: Explicit content, hate speech, threats, spam links, scams, offensive language, bullying
3. DELETED - Comment should be deleted ONLY if:
   - Spam, gibberish, or completely meaningless (not just off-topic)
   - Random characters, meaningless text, or obvious spam
   Examples: "asdfghjkl", "123456", obvious spam patterns, completely meaningless text

IMPORTANT - BE LENIENT:
- If comment is related to the post → APPROVE
- If comment is off-topic BUT nice/positive/friendly → APPROVE (don't delete just because it's off-topic)
- If comment is inappropriate/problematic → REJECT
- If comment is spam/gibberish/meaningless → DELETE
- DO NOT delete comments just because they're off-topic - only delete if they're actually problematic or meaningless

Respond ONLY in valid JSON format (no markdown, no explanations):
{
  "decision": "approved" | "rejected" | "deleted",
  "reason": "Brief reason for the decision"
}`;

    // Use retry logic for API calls (reduce retries when quota is low)
    const maxRetries = shouldUseConservativeMode() ? 1 : 2; // Only 1 retry when quota is critical
    const baseDelay = shouldUseConservativeMode() ? 3000 : 2000; // Longer delay when quota is low
    
    const apiResult = await retryWithBackoff(async () => {
      return await model.generateContent(prompt);
    }, maxRetries, baseDelay);
    
    const response = await apiResult.response;
    const text = response.text();
    
    // Extract JSON from response
    let jsonText = text.trim();
    if (jsonText.startsWith("```json")) {
      jsonText = jsonText.replace(/```json\n?/g, "").replace(/```\n?/g, "");
    } else if (jsonText.startsWith("```")) {
      jsonText = jsonText.replace(/```\n?/g, "");
    }

    const moderation = JSON.parse(jsonText);
    const decision = moderation.decision?.toLowerCase() || "approved";
    
    const moderationResult = {
      isApproved: decision === "approved",
      isRejected: decision === "rejected",
      isDeleted: decision === "deleted",
      reason: moderation.reason || ""
    };
    
    // Cache the result (saves API calls for free tier)
    moderationCache.set(cacheKey, {
      result: moderationResult,
      timestamp: Date.now()
    });
    
    return moderationResult;
  } catch (error: any) {
    console.error("❌ Error moderating comment:", error.message);
    
    // If it's a quota error, use fallback filter instead of auto-approving
    if (isQuotaError(error)) {
      const quotaStatus = getQuotaStatus();
      const resetTime = quotaStatus.willResetAt.toLocaleString("en-US", { timeZone: "Asia/Manila" });
      const resetDate = quotaStatus.willResetAt.toLocaleDateString("en-US", { timeZone: "Asia/Manila", weekday: 'long', year: 'numeric', month: 'long', day: 'numeric' });
      const resetTimeOnly = quotaStatus.willResetAt.toLocaleTimeString("en-US", { timeZone: "Asia/Manila", hour: '2-digit', minute: '2-digit' });
      
      console.error("\n" + "=".repeat(70));
      console.error("❌ GEMINI API QUOTA EXCEEDED - COMMENT MODERATION");
      console.error("=".repeat(70));
      console.error(`📊 Current Usage: ${quotaStatus.count}/${quotaStatus.limit} requests (${quotaStatus.percentage}%)`);
      console.error(`⏰ RESET TIME: ${resetDate} at ${resetTimeOnly} (Philippine Time)`);
      console.error(`⏳ Time Remaining: ${quotaStatus.hoursUntilReset} hour(s)`);
      console.error(`🔄 Using fallback keyword filter for comments until quota resets`);
      console.error("=".repeat(70) + "\n");
      
      // Use keyword filter as fallback
      const fallback = simpleKeywordFilter(comment);
      const fallbackResult = { isApproved: fallback.isApproved, isRejected: fallback.isRejected, isDeleted: false, reason: fallback.reason };
      
      // Cache fallback result
      moderationCache.set(cacheKey, {
        result: fallbackResult,
        timestamp: Date.now()
      });
      
      return fallbackResult;
    }
    
    // For other errors, use fallback filter
    const fallback = simpleKeywordFilter(comment);
    const defaultResult = { isApproved: fallback.isApproved, isRejected: fallback.isRejected, isDeleted: false, reason: fallback.reason };
    
    // Cache default result
    moderationCache.set(cacheKey, {
      result: defaultResult,
      timestamp: Date.now()
    });
    
    return defaultResult;
  }
}

// POST /api/posts/create - Create post with AI moderation
app.post("/api/posts/create", async (req: Request, res: Response) => {
  // Handle payload too large error
  if ((req as any).error && (req as any).error.type === 'entity.too.large') {
    console.log("❌ Payload too large error");
    return res.status(413).json({ 
      success: false, 
      message: "Request payload too large. Please reduce image/video sizes or upload fewer media files." 
    });
  }

  console.log("============================================================");
  console.log("📝 POST /api/posts/create - Request received");
  console.log("⏰ Time:", new Date().toISOString());
  console.log("🌐 IP:", req.ip || req.socket.remoteAddress);
  
  // Log request size instead of full body to avoid issues
  const requestSize = JSON.stringify(req.body).length;
  console.log("📦 Request size:", (requestSize / 1024 / 1024).toFixed(2), "MB");
  
  const { authorId, authorEmail, authorName, content, imageUrls = [], videoUrls = [], videoThumbnailUrls = [] } = req.body;

  if (!authorId || !authorEmail || !authorName) {
    console.log("❌ Validation failed: Author information is required");
    return res.status(400).json({ success: false, message: "Author information is required" });
  }

  if (!content && imageUrls.length === 0 && videoUrls.length === 0) {
    console.log("❌ Validation failed: Post must have content, image, or video");
    return res.status(400).json({ success: false, message: "Post must have content, image, or video" });
  }
  console.log("✅ Validation passed");

  try {
    console.log("🤖 Starting AI Moderation...");
    console.log("📋 Post content:", {
      hasText: !!(content && content.trim().length > 0),
      imageCount: imageUrls.length,
      videoCount: videoUrls.length,
      thumbnailCount: videoThumbnailUrls.length
    });
    
    // ================================================================================================
    // CRITICAL: AI MODERATION IS ALWAYS APPLIED TO ALL CONTENT IN THE POST
    // ================================================================================================
    // When a post is created, ALL content (text, images, videos) is moderated by AI.
    // This ensures security and content quality.
    //
    // Examples:
    // - Post with text only → text is moderated
    // - Post with images only → images are moderated
    // - Post with videos only → videos are moderated
    // - Post with text + images → both text and images are moderated
    // - Post with text + videos → both text and videos are moderated
    // - Post with images + videos → both images and videos are moderated
    // - Post with text + images + videos → ALL (text + images + videos) are moderated
    //
    // THIS IS BY DESIGN: Every post creation triggers full moderation of ALL content types present.
    // ================================================================================================
    
    // AI Moderation: Analyze text content
    // Moderates text if present in the post
    let textModeration: { isApproved: boolean; isRejected: boolean; isFlagged: boolean; reason?: string; confidence: number } = { isApproved: true, isRejected: false, isFlagged: false, confidence: 1.0 };
    if (content && content.trim().length > 0) {
      console.log("📝 Analyzing text content...");
      textModeration = await moderateTextContent(content);
      console.log("📝 Text moderation result:", JSON.stringify(textModeration));
    } else {
      console.log("📝 No text content to moderate (post has no text)");
    }

    // AI Moderation: Analyze images
    // Moderates ALL images if present in the post
    let imageModerationResults: Array<{ isApproved: boolean; isRejected: boolean; isFlagged: boolean; reason?: string }> = [];
    if (imageUrls.length > 0) {
      console.log(`🖼️  Analyzing ${imageUrls.length} image(s)...`);
      for (const imageUrl of imageUrls) {
        const imgMod = await moderateImageContent(imageUrl);
        imageModerationResults.push(imgMod);
        console.log("🖼️  Image moderation result:", JSON.stringify(imgMod));
      }
    } else {
      console.log("🖼️  No images to moderate (post has no images)");
    }

    // AI Moderation: Analyze videos (both thumbnails and video URLs)
    // Moderates ALL videos if present in the post
    let videoModerationResults: Array<{ isApproved: boolean; isRejected: boolean; isFlagged: boolean; reason?: string }> = [];
    if (videoUrls.length > 0 || videoThumbnailUrls.length > 0) {
      console.log(`🎥 Analyzing ${videoUrls.length} video(s) with ${videoThumbnailUrls.length} thumbnail(s)...`);
      
      // Moderate each video (use thumbnail if available, otherwise use video URL)
      const videoCount = Math.max(videoUrls.length, videoThumbnailUrls.length);
      for (let i = 0; i < videoCount; i++) {
        const videoUrl = videoUrls[i] || '';
        const thumbnailUrl = videoThumbnailUrls[i] || '';
        
        // Check if we should use fallback (no AI or quota exceeded)
        const quotaStatus = getQuotaStatus();
        const useFallback = !genAI || quotaStatus.count >= FREE_TIER_DAILY_LIMIT;
        
        if (useFallback) {
          console.log(`⚠️  Using fallback video moderation (AI unavailable or quota exceeded)`);
          const vidMod = await fallbackVideoModeration(videoUrl, thumbnailUrl);
          videoModerationResults.push(vidMod);
          console.log("🎥 Video moderation result (fallback):", JSON.stringify(vidMod));
        } else {
          // Use thumbnail moderation (images are easier to moderate with AI)
          const vidMod = thumbnailUrl 
            ? await moderateImageContent(thumbnailUrl)
            : await fallbackVideoModeration(videoUrl);
          videoModerationResults.push(vidMod);
          console.log("🎥 Video moderation result:", JSON.stringify(vidMod));
        }
      }
    } else {
      console.log("🎥 No videos to moderate (post has no videos)");
    }

    // Determine final moderation status
    const hasRejection = textModeration.isRejected ||
                        imageModerationResults.some((r: any) => r.isRejected) ||
                        videoModerationResults.some((r: any) => r.isRejected);

    const hasFlag = textModeration.isFlagged ||
                   imageModerationResults.some((r: any) => r.isFlagged) ||
                   videoModerationResults.some((r: any) => r.isFlagged);

    let status = hasRejection ? "rejected" : (hasFlag ? "pending" : "approved");
    let moderationReason = hasRejection
      ? (textModeration.isRejected ? (textModeration.reason || "Inappropriate content") :
         (imageModerationResults.find((r: any) => r.isRejected)?.reason ||
         videoModerationResults.find((r: any) => r.isRejected)?.reason || "Inappropriate content"))
      : (hasFlag ? "Flagged for manual review" : "Auto-approved by AI");

    // ================================================================================================
    // ADMIN PRIVILEGE: Auto-approve flagged posts (but still reject inappropriate content)
    // ================================================================================================
    let wasFlaggedButAutoApproved = false;
    const authorDoc = await db.collection("users").doc(authorId).get();
    const isAdmin = authorDoc.exists && authorDoc.data()?.role === "admin";

    if (isAdmin && status === "pending") {
      // Admin post was flagged (uncertain) → auto-approve
      console.log("⚠️  Admin post was flagged by AI, but auto-approving due to admin privileges");
      wasFlaggedButAutoApproved = true;
      status = "approved";
      moderationReason = "Auto-approved (admin post was flagged by AI but approved due to admin privileges)";
    } else if (isAdmin && status === "rejected") {
      // Admin post was rejected (inappropriate) → still reject, but notify admin
      console.log("❌ Admin post was rejected by AI - inappropriate content detected");
    }

    console.log("\n📊 Final Moderation Decision:");
    console.log("   Status:", status);
    console.log("   Reason:", moderationReason);
    console.log("   Author is Admin:", isAdmin);
    if (wasFlaggedButAutoApproved) {
      console.log("   ⚠️  Post was flagged but auto-approved (admin privilege)");
    }

    // Create post document
    // IMPORTANT: Rejected posts are NOT saved to database - only send notification
    if (status === "rejected") {
      console.log("\n❌ Post rejected by AI - NOT saving to database");
      console.log("📧 Sending rejection notification to author...");
      
      // Generate a temporary post ID for notification (won't be saved to DB)
      const tempPostId = db.collection("_temp").doc().id;
      
      await db.collection("notifications").add({
        userId: authorId,
        userEmail: authorEmail,
        title: "Post Rejected",
        message: `Your post was rejected: ${moderationReason}`,
        type: "post_rejected",
        postId: tempPostId,
        isRead: false,
        createdAt: admin.firestore.FieldValue.serverTimestamp()
      });
      console.log("   Notification sent: Post Rejected");
      
      console.log("\n✅ Post rejection handled (not saved to database)");
      console.log("📤 Sending response to client...");
      console.log("=".repeat(60) + "\n");

      return res.json({
        success: true,
        postId: null,
        status: "rejected",
        message: "Post rejected: " + moderationReason
      });
    }

    // Only save approved or pending posts to database
    console.log("\n💾 Creating post in Firestore...");
    const postRef = db.collection("posts").doc();
    const postData = {
      id: postRef.id,
      authorId,
      authorEmail,
      authorName,
      content: content || "",
      imageUrls: imageUrls || [],
      videoUrls: videoUrls || [],
      videoThumbnailUrls: videoThumbnailUrls || [],
      likes: 0,
      commentsCount: 0,
      comments: [], // Comments array in post document (Facebook-style structure)
      flagsCount: 0,
      status, // "approved" or "pending" (rejected posts never reach here)
      moderationReason,
      moderationDetails: {
        textModeration,
        imageModeration: imageModerationResults,
        videoModeration: videoModerationResults
      },
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
      updatedAt: admin.firestore.FieldValue.serverTimestamp()
    };

    await postRef.set(postData);
    console.log("   Post ID:", postRef.id);
    console.log("✅ Post saved to Firestore successfully");

    // Send notification to author based on status
    console.log("\n📧 Sending notification to author...");
    if (status === "approved") {
      if (wasFlaggedButAutoApproved) {
        // Admin post was flagged but auto-approved
        await db.collection("notifications").add({
          userId: authorId,
          userEmail: authorEmail,
          title: "Post Approved (Flagged by AI)",
          message: `Your post was flagged by AI for review, but was auto-approved due to your admin privileges. Reason: ${moderationReason}`,
          type: "post_approved",
          postId: postRef.id,
          deepLink: `expressora://post/${postRef.id}`,
          isRead: false,
          createdAt: admin.firestore.FieldValue.serverTimestamp()
        });
        console.log("   Notification sent: Post Approved (was flagged but auto-approved for admin)");
      } else {
        // Normal approval (always send notification)
        await db.collection("notifications").add({
          userId: authorId,
          userEmail: authorEmail,
          title: "Post Approved",
          message: "Your post has been approved and is now visible to the community.",
          type: "post_approved",
          postId: postRef.id,
          deepLink: `expressora://post/${postRef.id}`,
          isRead: false,
          createdAt: admin.firestore.FieldValue.serverTimestamp()
        });
        console.log("   Notification sent: Post Approved");
      }
    } else if (status === "pending") {
      // Only regular users reach here (admin posts are auto-approved above)
      // Notify user about flagged post
      console.log("   Notifying user about flagged post...");
      await db.collection("notifications").add({
        userId: authorId,
        userEmail: authorEmail,
        title: "Post Flagged for Review",
        message: "Your post has been flagged for manual review. It will be reviewed by an admin shortly.",
        type: "post_flagged",
        postId: postRef.id,
        isRead: false,
        createdAt: admin.firestore.FieldValue.serverTimestamp()
      });
      console.log("   Notification sent to user: Post Flagged for Review");
      
      // Also notify admins about flagged post
      console.log("   Notifying admins about flagged post...");
      const adminUsers = await db.collection("users").where("role", "==", "admin").get();
      for (const adminDoc of adminUsers.docs) {
        await db.collection("notifications").add({
          userId: adminDoc.id,
          userEmail: adminDoc.data().email,
          title: "Post Flagged",
          message: `A new post by ${postData.authorName} has been flagged for review.`,
          type: "post_flagged",
          postId: postRef.id,
          deepLink: `expressora://post/${postRef.id}`,
          isRead: false,
          createdAt: admin.firestore.FieldValue.serverTimestamp()
        });
        console.log(`      Notification sent to admin: ${adminDoc.data().email}`);
      }
    }

    console.log("\n✅ Post creation successful!");
    console.log("📤 Sending response to client...");
    console.log("=".repeat(60) + "\n");

    return res.json({
      success: true,
      postId: postRef.id,
      status,
      message: status === "approved" ? "Post created and approved" :
               status === "rejected" ? "Post rejected" :
               "Post flagged for manual review"
    });
  } catch (error: any) {
    console.error("\n" + "=".repeat(60));
    console.error("❌ ERROR creating post:");
    console.error("   Message:", error.message);
    console.error("   Stack:", error.stack);
    console.error("=".repeat(60) + "\n");
    
    // Provide helpful error messages based on error type
    let errorMessage = "Failed to create post";
    let helpfulMessage = "";
    
    if (error.message?.includes("payload") || error.message?.includes("too large") || error.message?.includes("413")) {
      errorMessage = "Request payload too large";
      helpfulMessage = "To fix this: 1) Reduce the number of images/videos attached, 2) Use smaller image sizes, or 3) Compress your media files before uploading.";
    } else if (error.message?.includes("network") || error.message?.includes("timeout") || error.message?.includes("ECONNREFUSED")) {
      errorMessage = "Network error";
      helpfulMessage = "Please check your internet connection and try again.";
    } else if (error.message?.includes("AI") || error.message?.includes("moderation")) {
      errorMessage = "AI moderation error";
      helpfulMessage = "The content moderation service is temporarily unavailable. Please try again in a few moments.";
    } else {
      errorMessage = `Failed to create post: ${error.message}`;
      helpfulMessage = "Please try again. If the problem persists, contact support.";
    }
    
    return res.status(500).json({ 
      success: false, 
      message: helpfulMessage ? `${errorMessage}. ${helpfulMessage}` : errorMessage
    });
  }
});

// GET /api/posts - Get approved posts (paginated)
app.get("/api/posts", async (req: Request, res: Response) => {
  const { page = 1, limit = 20, userId } = req.query;
  const pageNum = parseInt(page as string) || 1;
  const limitNum = Math.min(parseInt(limit as string) || 20, 50);
  const offset = (pageNum - 1) * limitNum;

  try {
    console.log("📋 GET /api/posts - Fetching approved posts");
    console.log("   Page:", pageNum, "Limit:", limitNum);

    // TEMPORARY WORKAROUND: Fetch all posts and filter in memory while index is building
    console.log("⚠️  Using temporary workaround (index is building)...");
    const snapshot = await db.collection("posts")
      .orderBy("createdAt", "desc")
      .limit(100)
      .get();

    const allPosts = snapshot.docs.map(doc => {
      const data = doc.data();
      const likedBy = data.likedBy || [];
      return {
        id: doc.id,
        ...data,
        createdAt: data.createdAt?.toMillis() || Date.now(),
        updatedAt: data.updatedAt?.toMillis() || null,
        isLiked: userId ? likedBy.includes(userId as string) : false
      };
    });

    // Filter approved posts in memory
    const approvedPosts = allPosts.filter((post: any) => post.status === "approved");
    
    // Sort by updatedAt (if edited) or createdAt (if not edited), descending (newest first)
    // This ensures edited posts appear at the top
    approvedPosts.sort((a: any, b: any) => {
      const aTime = a.updatedAt && a.updatedAt > a.createdAt ? a.updatedAt : a.createdAt;
      const bTime = b.updatedAt && b.updatedAt > b.createdAt ? b.updatedAt : b.createdAt;
      return bTime - aTime; // Descending order (newest first)
    });

    // Apply pagination
    const paginatedPosts = approvedPosts.slice(offset, offset + limitNum);
    const hasMore = approvedPosts.length > offset + limitNum;

    console.log(`✅ Found ${approvedPosts.length} approved posts, returning ${paginatedPosts.length} for page ${pageNum}`);

    return res.json({
      success: true,
      posts: paginatedPosts,
      page: pageNum,
      limit: limitNum,
      hasMore: hasMore
    });
  } catch (error: any) {
    console.error("❌ Error fetching posts:", error.message);
    return res.status(500).json({ success: false, message: `Failed to fetch posts: ${error.message}` });
  }
});

// POST /api/posts/:id/like - Like/unlike post
app.post("/api/posts/:id/like", async (req: Request, res: Response) => {
  const { id } = req.params;
  const { userId, userEmail, userName } = req.body;

  if (!userId || !userEmail) {
    return res.status(400).json({ success: false, message: "User information is required" });
  }

  try {
    const postRef = db.collection("posts").doc(id);
    const postDoc = await postRef.get();

    if (!postDoc.exists) {
      return res.status(404).json({ success: false, message: "Post not found" });
    }

    const postData = postDoc.data()!;
    const likedBy = postData.likedBy || [];
    const isLiked = likedBy.includes(userId);

    let newLikedBy: string[];
    let newLikes: number;

    if (isLiked) {
      // Unlike
      newLikedBy = likedBy.filter((uid: string) => uid !== userId);
      newLikes = Math.max(0, (postData.likes || 0) - 1);

      // Delete notification when unliking
      if (postData.authorId !== userId) {
        try {
          console.log(`🗑️  Deleting like notification for post ${id}, liker: ${userId}, author: ${postData.authorId}`);
          const notificationsSnapshot = await db.collection("notifications")
            .where("userId", "==", postData.authorId)
            .where("type", "==", "post_liked")
            .where("postId", "==", id)
            .where("likerId", "==", userId)
            .get();
          
          if (notificationsSnapshot.empty) {
            console.log(`⚠️  No notification found to delete (post ${id}, liker: ${userId})`);
          } else {
            const batch = db.batch();
            let deletedCount = 0;
            notificationsSnapshot.forEach((doc) => {
              batch.delete(doc.ref);
              deletedCount++;
            });
            await batch.commit();
            console.log(`✅ Deleted ${deletedCount} notification(s) for unliked post ${id}`);
          }
        } catch (e) {
          console.error("❌ Error deleting unlike notification:", e);
        }
      }
    } else {
      // Like
      newLikedBy = [...likedBy, userId];
      newLikes = (postData.likes || 0) + 1;

      // Send notification to post author
      if (postData.authorId !== userId) {
        // Get userName (firstname + lastname) from request or Firestore
        // Priority: userName from request > Firestore firstname+lastname > email
        let likerName = null;
        
        // First, try to use userName from request body
        if (userName && typeof userName === 'string' && userName.trim().length > 0) {
          likerName = userName.trim();
          console.log(`✅ Using userName from request: "${likerName}"`);
        } else {
          // If not provided, fetch from Firestore
          try {
            const userDoc = await db.collection("users").doc(userId).get();
            if (userDoc.exists) {
              const userData = userDoc.data()!;
              const firstName = userData.firstName || "";
              const lastName = userData.lastName || "";
              likerName = `${firstName} ${lastName}`.trim();
              console.log(`✅ Fetched userName from Firestore: "${likerName}"`);
              // Only fallback to email if no firstname/lastname
              if (!likerName) {
                likerName = userEmail.split("@")[0] || userEmail;
                console.log(`⚠️  No firstname/lastname, using email prefix: "${likerName}"`);
              }
            } else {
              likerName = userEmail.split("@")[0] || userEmail;
              console.log(`⚠️  User not found in Firestore, using email prefix: "${likerName}"`);
            }
          } catch (e) {
            likerName = userEmail.split("@")[0] || userEmail;
            console.log(`⚠️  Error fetching user, using email prefix: "${likerName}"`);
          }
        }

        // Ensure we have a valid name (should never be null at this point, but just in case)
        if (!likerName) {
          likerName = userEmail.split("@")[0] || userEmail;
        }

        // Fetch profile picture URL from Firestore
        let triggeredByProfileUrl = "";
        try {
          const userDoc = await db.collection("users").doc(userId).get();
          if (userDoc.exists) {
            const userData = userDoc.data()!;
            triggeredByProfileUrl = userData.profile || userData.profilePicture || "";
          }
        } catch (e) {
          console.log(`⚠️  Error fetching profile picture for user ${userId}:`, e);
        }

        const notificationData = {
          userId: postData.authorId,
          userEmail: postData.authorEmail,
          title: "Post Liked",
          message: `${likerName} liked your post`, // Always use name (firstname + lastname)
          type: "post_liked",
          postId: id,
          likerId: userId, // Store liker's userId to identify notification for deletion
          triggeredByUserId: userId, // The liker's ID for profile picture
          triggeredByProfileUrl: triggeredByProfileUrl, // Profile picture URL
          deepLink: `expressora://post/${id}`,
          isRead: false,
          createdAt: admin.firestore.FieldValue.serverTimestamp()
        };
        
        await db.collection("notifications").add(notificationData);
        console.log(`✅ Created like notification: post ${id}, liker: ${userId} (${likerName}), author: ${postData.authorId}`);
      }
    }

    // DON'T update updatedAt when someone likes/unlikes
    // Only update likes and likedBy array
    // updatedAt should only be updated when owner edits the post
    await postRef.update({
      likes: newLikes,
      likedBy: newLikedBy
      // updatedAt is NOT updated - only when owner edits
    });

    return res.json({
      success: true,
      isLiked: !isLiked,
      likes: newLikes
    });
  } catch (error: any) {
    console.error("❌ Error liking post:", error.message);
    return res.status(500).json({ success: false, message: `Failed to like post: ${error.message}` });
  }
});

// POST /api/posts/:id/comment - Add comment with AI moderation
app.post("/api/posts/:id/comment", async (req: Request, res: Response) => {
  const { id } = req.params;
  const { userId, userEmail, userName, message } = req.body;

  if (!userId || !userEmail || !userName || !message) {
    return res.status(400).json({ success: false, message: "Comment information is required" });
  }

  try {
    const postRef = db.collection("posts").doc(id);
    const postDoc = await postRef.get();

    if (!postDoc.exists) {
      return res.status(404).json({ success: false, message: "Post not found" });
    }

    const postData = postDoc.data()!;
    const postContent = postData.content || "";

    // AI Moderation for comment
    console.log("🤖 Moderating comment with AI...");
    const commentModeration = await moderateCommentContent(message, postContent);
    console.log("📝 Comment moderation result:", JSON.stringify(commentModeration));

    let commentStatus = "approved";
    let commentModerationReason = "";

    if (commentModeration.isDeleted) {
      commentStatus = "deleted";
      commentModerationReason = commentModeration.reason || "Comment is irrelevant to the post";
    } else if (commentModeration.isRejected) {
      commentStatus = "rejected";
      commentModerationReason = commentModeration.reason || "Comment contains inappropriate content";
    }

    // Create comment object (will be added to comments array in post document)
    const commentId = db.collection("_temp").doc().id; // Generate unique ID
    const now = admin.firestore.Timestamp.now();
    const commentData = {
      id: commentId,
      postId: id,
      userId,
      userEmail,
      userName, // firstname + lastname
      message,
      likes: 0,
      likedBy: [],
      status: commentStatus,
      moderationReason: commentModerationReason,
      replies: [], // Nested replies array (Facebook-style)
      createdAt: now,
      updatedAt: now
    };

    // Update post comments array only if approved
    // Use transaction to safely update array
    if (commentStatus === "approved") {
      await db.runTransaction(async (transaction) => {
        const postDoc = await transaction.get(postRef);
        if (!postDoc.exists) {
          throw new Error("Post not found");
        }
        const currentData = postDoc.data()!;
        const currentComments = currentData.comments || [];
        
        // Check for duplicate comment (same user, same message within last 30 seconds)
        // This prevents accidental double submissions
        const thirtySecondsAgo = admin.firestore.Timestamp.fromMillis(Date.now() - 30000);
        const hasDuplicate = currentComments.some((comment: any) => {
          const commentCreatedAt = comment.createdAt?.toMillis ? comment.createdAt.toMillis() :
                                   (comment.createdAt?._seconds ? comment.createdAt._seconds * 1000 : 0);
          const commentTime = commentCreatedAt;
          const isRecent = commentTime > thirtySecondsAgo.toMillis();
          return comment.userId === userId &&
                 comment.message === message &&
                 isRecent;
        });
        
        if (hasDuplicate) {
          throw new Error("Duplicate comment detected. Please wait a moment before commenting again.");
        }
        
        transaction.update(postRef, {
          comments: [...currentComments, commentData],
          commentsCount: admin.firestore.FieldValue.increment(1)
          // DON'T update updatedAt when adding comment - only update when owner edits content
        });
      });

      // Notification logic:
      // - If commenter is NOT the post author: notify post author only
      // - If commenter IS the post author: notify ALL other users who commented on the post
      if (postData.authorId !== userId) {
        // Fetch profile picture URL from Firestore
        let triggeredByProfileUrl = "";
        try {
          const userDoc = await db.collection("users").doc(userId).get();
          if (userDoc.exists) {
            const userData = userDoc.data()!;
            triggeredByProfileUrl = userData.profile || userData.profilePicture || "";
          }
        } catch (e) {
          console.log(`⚠️  Error fetching profile picture for user ${userId}:`, e);
        }

        // Other user (not owner) commented - notify post author only
        await db.collection("notifications").add({
          userId: postData.authorId,
          userEmail: postData.authorEmail,
          title: "New Comment",
          message: `${userName} commented on your post`,
          type: "post_commented",
          postId: id,
          commentId: commentId,
          triggeredByUserId: userId, // The commenter's ID
          triggeredByProfileUrl: triggeredByProfileUrl, // Profile picture URL
          deepLink: `expressora://post/${id}#comment-${commentId}`,
          isRead: false,
          createdAt: admin.firestore.FieldValue.serverTimestamp()
        });
        console.log(`✅ Sent comment notification to post author: ${postData.authorId}`);
      } else {
        // Post owner commented on their own post - notify ALL other users who commented
        // This works whether owner is replying to a specific comment or just commenting generally
        // Use the OLD comments list (before adding new comment) to find existing commenters
        const existingComments = postData.comments || [];
        const allCommenters = new Set<string>();
        
        console.log(`📝 Post owner (${userId}) commented on their own post. Finding all other commenters to notify...`);
        console.log(`📝 Existing comments count: ${existingComments.length}`);
        
        // Get ALL unique users who commented on this post BEFORE the new comment
        // Include both parent comments and nested replies
        existingComments.forEach((comment: any) => {
          // Add parent comment author (if not the post owner)
          if (comment.userId && 
              comment.status === "approved" && 
              comment.userId !== userId && 
              comment.userId !== postData.authorId) {
            allCommenters.add(comment.userId);
            console.log(`   ✅ Found commenter: ${comment.userId}`);
          }
          
          // Add all reply authors (if not the post owner)
          if (comment.replies && Array.isArray(comment.replies)) {
            comment.replies.forEach((reply: any) => {
              if (reply.userId && 
                  reply.status === "approved" && 
                  reply.userId !== userId && 
                  reply.userId !== postData.authorId) {
                allCommenters.add(reply.userId);
                console.log(`   ✅ Found reply author: ${reply.userId}`);
              }
            });
          }
        });
        
        console.log(`📝 Total unique commenters to notify: ${allCommenters.size}`);
        
        // Send notification to ALL other commenters
        // Important: Owner's comment is treated as a reply to all commenters
        if (allCommenters.size > 0) {
          // Fetch profile picture URL for post owner
          let triggeredByProfileUrl = "";
          try {
            const userDoc = await db.collection("users").doc(userId).get();
            if (userDoc.exists) {
              const userData = userDoc.data()!;
              triggeredByProfileUrl = userData.profile || userData.profilePicture || "";
            }
          } catch (e) {
            console.log(`⚠️  Error fetching profile picture for user ${userId}:`, e);
          }

          const notificationPromises = Array.from(allCommenters).map(async (commenterId: string) => {
            try {
              // Get commenter's email from Firestore
              const commenterDoc = await db.collection("users").doc(commenterId).get();
              if (commenterDoc.exists) {
                const commenterData = commenterDoc.data()!;
                const commenterEmail = commenterData.email || "";
                
                await db.collection("notifications").add({
                  userId: commenterId,
                  userEmail: commenterEmail,
                  title: "New Reply",
                  message: `${userName} (post owner) replied to your comment`,
                  type: "post_commented",
                  postId: id,
                  commentId: commentId, // The new comment ID from owner
                  triggeredByUserId: userId, // The post owner's ID
                  triggeredByProfileUrl: triggeredByProfileUrl, // Profile picture URL
                  deepLink: `expressora://post/${id}#comment-${commentId}`,
                  isRead: false,
                  createdAt: admin.firestore.FieldValue.serverTimestamp()
                });
                console.log(`✅ Sent notification to commenter: ${commenterId} (${commenterEmail})`);
              } else {
                console.warn(`⚠️ Commenter document not found: ${commenterId}`);
              }
            } catch (error: any) {
              console.error(`❌ Error sending notification to commenter ${commenterId}:`, error.message);
            }
          });
          
          await Promise.all(notificationPromises);
          console.log(`✅ Successfully sent notifications to ${allCommenters.size} commenter(s) on post ${id}`);
        } else {
          console.log(`ℹ️ No other commenters to notify on post ${id} (owner is the only commenter)`);
        }
      }
    } else {
      // Send notification to comment author about rejection/deletion
      await db.collection("notifications").add({
        userId: userId,
        userEmail: userEmail,
        title: commentStatus === "deleted" ? "Comment Deleted" : "Comment Rejected",
        message: `Your comment was ${commentStatus}: ${commentModerationReason}`,
        type: commentStatus === "deleted" ? "comment_deleted" : "comment_rejected",
        postId: id,
          commentId: commentId,
        isRead: false,
        createdAt: admin.firestore.FieldValue.serverTimestamp()
      });
    }

    return res.json({
      success: true,
      comment: {
        ...commentData,
        createdAt: now.toMillis(),
        updatedAt: now.toMillis(),
        status: commentStatus,
        moderationReason: commentModerationReason
      },
      message: commentStatus === "approved" ? "Comment posted successfully" :
               commentStatus === "deleted" ? "Comment deleted: " + commentModerationReason :
               "Comment rejected: " + commentModerationReason
    });
  } catch (error: any) {
    console.error("❌ Error adding comment:", error.message);
    return res.status(500).json({ success: false, message: `Failed to add comment: ${error.message}` });
  }
});

// GET /api/posts/:id/comments - Get comments for a post (from comments array in post document)
app.get("/api/posts/:id/comments", async (req: Request, res: Response) => {
  const { id } = req.params;
  const { userId } = req.query;

  try {
    const postDoc = await db.collection("posts").doc(id).get();
    
    if (!postDoc.exists) {
      return res.status(404).json({ success: false, message: "Post not found" });
    }

    const postData = postDoc.data()!;
    const commentsArray = postData.comments || [];

    // Filter approved comments only and process them
    const allComments = commentsArray
      .filter((c: any) => c.status === "approved")
      .map((comment: any) => {
        const likedBy = comment.likedBy || [];
        const createdAt = comment.createdAt?.toMillis ? comment.createdAt.toMillis() : 
                         (comment.createdAt?._seconds ? comment.createdAt._seconds * 1000 : Date.now());
        const updatedAt = comment.updatedAt?.toMillis ? comment.updatedAt.toMillis() : 
                         (comment.updatedAt?._seconds ? comment.updatedAt._seconds * 1000 : createdAt);
        
      return {
          ...comment,
          createdAt,
          updatedAt,
          isLiked: userId ? likedBy.includes(userId as string) : false,
          replies: (comment.replies || []).map((reply: any) => {
            const replyLikedBy = reply.likedBy || [];
            const replyCreatedAt = reply.createdAt?.toMillis ? reply.createdAt.toMillis() : 
                                  (reply.createdAt?._seconds ? reply.createdAt._seconds * 1000 : Date.now());
            const replyUpdatedAt = reply.updatedAt?.toMillis ? reply.updatedAt.toMillis() : 
                                  (reply.updatedAt?._seconds ? reply.updatedAt._seconds * 1000 : replyCreatedAt);
            return {
              ...reply,
              createdAt: replyCreatedAt,
              updatedAt: replyUpdatedAt,
              isLiked: userId ? replyLikedBy.includes(userId as string) : false
            };
          })
      };
    });

    // Sort by createdAt ascending (oldest first)
    allComments.sort((a: any, b: any) => a.createdAt - b.createdAt);

    return res.json({
      success: true,
      comments: allComments
    });
  } catch (error: any) {
    console.error("❌ Error fetching comments:", error.message);
    return res.status(500).json({ success: false, message: `Failed to fetch comments: ${error.message}` });
  }
});

// POST /api/posts/:id/flag - Report post
app.post("/api/posts/:id/flag", async (req: Request, res: Response) => {
  const { id } = req.params;
  const { userId, userEmail, reason, otherReason = "" } = req.body;

  if (!userId || !userEmail || !reason) {
    return res.status(400).json({ success: false, message: "Flag information is required" });
  }

  const validReasons = [
    "irrelevant_or_off_topic",
    "spam_or_advertisement",
    "harassment_or_hate_speech",
    "inappropriate_nsfw_content",
    "violence_or_dangerous_content",
    "misinformation_about_sign_language",
    "impersonation_or_fake_identity",
    "harmful_or_offensive_gestures",
    "copyright_violation",
    "other"
  ];

  if (!validReasons.includes(reason)) {
    return res.status(400).json({ success: false, message: "Invalid reason" });
  }

  if (reason === "other" && !otherReason.trim()) {
    return res.status(400).json({ success: false, message: "Please specify the reason" });
  }

  try {
    const postRef = db.collection("posts").doc(id);
    const postDoc = await postRef.get();

    if (!postDoc.exists) {
      return res.status(404).json({ success: false, message: "Post not found" });
    }

    // Check if user already flagged this post
    const existingFlags = await postRef.collection("flags")
      .where("userId", "==", userId)
      .get();

    if (!existingFlags.empty) {
      return res.status(400).json({ success: false, message: "You have already flagged this post" });
    }

    // Create flag document
    const flagRef = postRef.collection("flags").doc();
    await flagRef.set({
      id: flagRef.id,
      postId: id,
      userId,
      userEmail,
      reason,
      otherReason: reason === "other" ? otherReason : "",
      createdAt: admin.firestore.FieldValue.serverTimestamp()
    });

    // Update post flags count
    await postRef.update({
      flagsCount: admin.firestore.FieldValue.increment(1),
      updatedAt: admin.firestore.FieldValue.serverTimestamp()
    });

    // Notify admins
    const adminUsers = await db.collection("users").where("role", "==", "admin").get();
    for (const adminDoc of adminUsers.docs) {
      await db.collection("notifications").add({
        userId: adminDoc.id,
        userEmail: adminDoc.data().email,
        title: "Post Flagged",
        message: `A post has been flagged: ${reason.replace(/_/g, " ")}`,
        type: "post_flagged",
        postId: id,
        deepLink: `expressora://post/${id}`,
        isRead: false,
        createdAt: admin.firestore.FieldValue.serverTimestamp()
      });
    }

    return res.json({
      success: true,
      message: "Post flagged successfully"
    });
  } catch (error: any) {
    console.error("❌ Error flagging post:", error.message);
    return res.status(500).json({ success: false, message: `Failed to flag post: ${error.message}` });
  }
});

// GET /api/posts/flagged - Get flagged posts (admin only)
app.get("/api/posts/flagged", async (req: Request, res: Response) => {
  const { adminEmail } = req.query;

  if (!adminEmail) {
    return res.status(400).json({ success: false, message: "Admin email is required" });
  }

  try {
    // Verify admin role
    const adminUser = await db.collection("users")
      .where("email", "==", adminEmail)
      .where("role", "==", "admin")
      .get();

    if (adminUser.empty) {
      return res.status(403).json({ success: false, message: "Admin access required" });
    }

    // Get flagged posts (pending or with flagsCount > 0)
    // TEMPORARY WORKAROUND: Fetch all posts and filter in memory while index is building
    console.log("📋 GET /api/posts/flagged - Fetching flagged posts");
    console.log("⚠️  Using temporary workaround (index is building)...");

    const allPostsSnapshot = await db.collection("posts")
      .orderBy("createdAt", "desc")
      .limit(100)
      .get();

    const allPosts = allPostsSnapshot.docs.map(doc => ({
      id: doc.id,
      ...doc.data(),
      createdAt: doc.data().createdAt?.toMillis() || Date.now()
    }));

    // Filter flagged posts (pending, flagged, or with flagsCount > 0)
    const flaggedPosts = allPosts.filter((post: any) =>
      post.status === "pending" ||
      post.status === "flagged" ||
      (post.flagsCount && post.flagsCount > 0)
    );

    // Sort by flagsCount desc, then createdAt desc
    flaggedPosts.sort((a: any, b: any) => {
      const flagsDiff = (b.flagsCount || 0) - (a.flagsCount || 0);
      if (flagsDiff !== 0) return flagsDiff;
      return (b.createdAt || 0) - (a.createdAt || 0);
    });

    const limitedFlaggedPosts = flaggedPosts.slice(0, 50);

    console.log(`✅ Found ${limitedFlaggedPosts.length} flagged posts`);

    const posts = await Promise.all(limitedFlaggedPosts.map(async (postData) => {
      // Get all flags for this post
      const flagsSnapshot = await db.collection("posts").doc(postData.id)
        .collection("flags")
        .orderBy("createdAt", "desc")
        .get();

      const flags = flagsSnapshot.docs.map(flagDoc => ({
        id: flagDoc.id,
        ...flagDoc.data(),
        createdAt: flagDoc.data().createdAt?.toMillis() || Date.now()
      }));

      return {
        ...postData,
        flags
      };
    }));

    return res.json({
      success: true,
      posts
    });
  } catch (error: any) {
    console.error("❌ Error fetching flagged posts:", error.message);
    return res.status(500).json({ success: false, message: `Failed to fetch flagged posts: ${error.message}` });
  }
});

// POST /api/posts/:id/moderate - Admin moderate post (approve/reject/delete)
app.post("/api/posts/:id/moderate", async (req: Request, res: Response) => {
  const { id } = req.params;
  const { adminEmail, action, reason } = req.body;

  if (!adminEmail || !action) {
    return res.status(400).json({ success: false, message: "Admin email and action are required" });
  }

  const validActions = ["approve", "reject", "delete"];
  if (!validActions.includes(action)) {
    return res.status(400).json({ success: false, message: "Invalid action" });
  }

  try {
    // Verify admin role
    const adminUser = await db.collection("users")
      .where("email", "==", adminEmail)
      .where("role", "==", "admin")
      .get();

    if (adminUser.empty) {
      return res.status(403).json({ success: false, message: "Admin access required" });
    }

    const postRef = db.collection("posts").doc(id);
    const postDoc = await postRef.get();

    if (!postDoc.exists) {
      return res.status(404).json({ success: false, message: "Post not found" });
    }

    const postData = postDoc.data()!;

    if (action === "delete") {
      console.log(`🗑️ Admin deleting post: ${id}`);
      
      // Delete all notifications related to this post (comments, likes, etc.)
      try {
        const notificationsSnapshot = await db.collection("notifications")
          .where("postId", "==", id)
          .get();
        
        if (!notificationsSnapshot.empty) {
          const batch = db.batch();
          notificationsSnapshot.forEach((doc) => {
            batch.delete(doc.ref);
          });
          await batch.commit();
          console.log(`✅ Deleted ${notificationsSnapshot.size} notification(s) for post ${id}`);
        }
      } catch (error: any) {
        console.error(`⚠️ Error deleting notifications for post ${id}:`, error.message);
        // Continue with post deletion even if notification deletion fails
      }

      // Delete all flags (if using subcollection)
      try {
        const flagsSnapshot = await postRef.collection("flags").get();
        if (!flagsSnapshot.empty) {
          const deleteFlags = flagsSnapshot.docs.map(doc => doc.ref.delete());
          await Promise.all(deleteFlags);
          console.log(`✅ Deleted ${flagsSnapshot.size} flag(s) for post ${id}`);
        }
      } catch (error: any) {
        console.error(`⚠️ Error deleting flags for post ${id}:`, error.message);
        // Continue with post deletion even if flag deletion fails
      }

      // Delete post document (this automatically deletes the comments array inside it)
      // Comments are stored in postData.comments array, so they will be deleted with the post
      await postRef.delete();
      console.log(`✅ Post ${id} deleted successfully (comments array automatically deleted with post)`);

      // Notify author
      await db.collection("notifications").add({
        userId: postData.authorId,
        userEmail: postData.authorEmail,
        title: "Post Deleted",
        message: `Your post was deleted by an admin${reason ? `: ${reason}` : ""}`,
        type: "post_deleted",
        postId: id,
        isRead: false,
        createdAt: admin.firestore.FieldValue.serverTimestamp()
      });
    } else if (action === "reject") {
      // Delete rejected post from database
      console.log(`🗑️ Admin rejecting and deleting post: ${id}`);
      
      // Delete all notifications related to this post (comments, likes, etc.)
      try {
        const notificationsSnapshot = await db.collection("notifications")
          .where("postId", "==", id)
          .get();
        
        if (!notificationsSnapshot.empty) {
          const batch = db.batch();
          notificationsSnapshot.forEach((doc) => {
            batch.delete(doc.ref);
          });
          await batch.commit();
          console.log(`✅ Deleted ${notificationsSnapshot.size} notification(s) for post ${id}`);
        }
      } catch (error: any) {
        console.error(`⚠️ Error deleting notifications for post ${id}:`, error.message);
        // Continue with post deletion even if notification deletion fails
      }

      // Delete all flags (if using subcollection)
      try {
        const flagsSnapshot = await postRef.collection("flags").get();
        if (!flagsSnapshot.empty) {
          const deleteFlags = flagsSnapshot.docs.map(doc => doc.ref.delete());
          await Promise.all(deleteFlags);
          console.log(`✅ Deleted ${flagsSnapshot.size} flag(s) for post ${id}`);
        }
      } catch (error: any) {
        console.error(`⚠️ Error deleting flags for post ${id}:`, error.message);
        // Continue with post deletion even if flag deletion fails
      }

      // Delete post document
      await postRef.delete();
      console.log(`✅ Post ${id} rejected and deleted successfully`);

      // Build detailed rejection message from moderation details (flag details)
      // Only use specific moderation reasons, remove "Flagged for manual review" text
      let rejectionDetails: string[] = [];
      const moderationDetails = postData.moderationDetails || {};
      
      // Helper function to clean reason (remove "flagged for manual review" text)
      const cleanReason = (reason: string): string => {
        return reason.replace(/flagged for manual review/gi, '').trim();
      };
      
      // Check text moderation (both rejected and flagged)
      if (moderationDetails.textModeration) {
        const textMod = moderationDetails.textModeration;
        if ((textMod.isRejected || textMod.isFlagged) && textMod.reason) {
          const cleanedReason = cleanReason(textMod.reason);
          if (cleanedReason && cleanedReason !== "Flagged for manual review") {
            rejectionDetails.push(`Text Moderation: ${cleanedReason}`);
          }
        }
      }
      
      // Check image moderation (both rejected and flagged)
      if (moderationDetails.imageModeration && Array.isArray(moderationDetails.imageModeration)) {
        const flaggedImages = moderationDetails.imageModeration.filter((img: any) => 
          (img.isRejected || img.isFlagged) && img.reason
        );
        if (flaggedImages.length > 0) {
          // Get unique reasons or combine if multiple images have same reason
          const imageReasons = new Set<string>();
          flaggedImages.forEach((img: any) => {
            const cleanedReason = cleanReason(img.reason);
            if (cleanedReason && !cleanedReason.toLowerCase().includes("flagged for manual review")) {
              imageReasons.add(cleanedReason);
            }
          });
          if (imageReasons.size > 0) {
            rejectionDetails.push(`Image Moderation: ${Array.from(imageReasons).join(', ')}`);
          }
        }
      }
      
      // Check video moderation (both rejected and flagged)
      if (moderationDetails.videoModeration && Array.isArray(moderationDetails.videoModeration)) {
        const flaggedVideos = moderationDetails.videoModeration.filter((vid: any) => 
          (vid.isRejected || vid.isFlagged) && vid.reason
        );
        if (flaggedVideos.length > 0) {
          // Get unique reasons or combine if multiple videos have same reason
          const videoReasons = new Set<string>();
          flaggedVideos.forEach((vid: any) => {
            const cleanedReason = cleanReason(vid.reason);
            if (cleanedReason && !cleanedReason.toLowerCase().includes("flagged for manual review")) {
              videoReasons.add(cleanedReason);
            }
          });
          if (videoReasons.size > 0) {
            rejectionDetails.push(`Video Moderation: ${Array.from(videoReasons).join(', ')}`);
          }
        }
      }
      
      // Build final message - automatic from flag details
      let rejectionMessage = "Your post was rejected by admin";
      if (rejectionDetails.length > 0) {
        rejectionMessage += ` due to:\n${rejectionDetails.join('\n')}`;
      } else {
        rejectionMessage += " due to: Inappropriate content";
      }

      // Notify author
      const notificationData: any = {
        userId: postData.authorId,
        userEmail: postData.authorEmail,
        title: "Post Rejected",
        message: rejectionMessage,
        type: "post_rejected",
        postId: id,
        isRead: false,
        createdAt: admin.firestore.FieldValue.serverTimestamp()
      };
      
      // Remove any undefined values to prevent Firestore errors
      const cleanNotificationData = Object.fromEntries(
        Object.entries(notificationData).filter(([_, value]) => value !== undefined)
      );
      
      await db.collection("notifications").add(cleanNotificationData);
    } else if (action === "approve") {
      // Update post status to approved
      // DON'T update updatedAt when moderating - only update when owner edits content
      const updateData: any = {
        status: "approved",
        moderationReason: reason || "Approved by admin"
      };

      await postRef.update(updateData);

      // Notify author
      const notificationData: any = {
        userId: postData.authorId,
        userEmail: postData.authorEmail,
        title: "Post Approved",
        message: "Your post has been approved and is now visible to the community.",
        type: "post_approved",
        postId: id,
        deepLink: `expressora://post/${id}`,
        isRead: false,
        createdAt: admin.firestore.FieldValue.serverTimestamp()
      };
      
      await db.collection("notifications").add(notificationData);
    }

    return res.json({
      success: true,
      message: `Post ${action}d successfully`
    });
  } catch (error: any) {
    console.error("❌ Error moderating post:", error.message);
    return res.status(500).json({ success: false, message: `Failed to moderate post: ${error.message}` });
  }
});

// PUT /api/posts/:id/edit - Edit post with AI moderation
app.put("/api/posts/:id/edit", async (req: Request, res: Response) => {
  const { id } = req.params;
  const { userId, authorEmail, content, imageUrls = [], videoUrls = [], videoThumbnailUrls = [] } = req.body;

  console.log("=".repeat(70));
  console.log("📝 EDIT POST REQUEST RECEIVED");
  console.log("=".repeat(70));
  console.log(`Post ID: ${id}`);
  console.log(`User ID: ${userId}`);
  console.log(`Author Email: ${authorEmail}`);
  console.log(`Content length: ${content ? content.length : 0}`);
  console.log(`Image URLs count: ${Array.isArray(imageUrls) ? imageUrls.length : 0}`);
  console.log(`Video URLs count: ${Array.isArray(videoUrls) ? videoUrls.length : 0}`);
  console.log(`Video Thumbnail URLs count: ${Array.isArray(videoThumbnailUrls) ? videoThumbnailUrls.length : 0}`);
  console.log("=".repeat(70));

  if (!userId || !authorEmail) {
    console.error("❌ Validation failed: User information is required");
    console.error(`   userId: ${userId ? 'provided' : 'missing'}`);
    console.error(`   authorEmail: ${authorEmail ? 'provided' : 'missing'}`);
    return res.status(400).json({ success: false, message: "User information is required" });
  }

  // Allow empty content if there are images or videos
  const hasContent = content && content.trim().length > 0;
  const hasImages = Array.isArray(imageUrls) && imageUrls.length > 0;
  const hasVideos = Array.isArray(videoUrls) && videoUrls.length > 0;
  
  if (!hasContent && !hasImages && !hasVideos) {
    console.error("❌ Validation failed: Post must have content, image, or video");
    console.error(`   hasContent: ${hasContent}`);
    console.error(`   hasImages: ${hasImages}`);
    console.error(`   hasVideos: ${hasVideos}`);
    return res.status(400).json({ success: false, message: "Post must have content, image, or video" });
  }

  console.log("✅ Validation passed");
  console.log(`   Content: ${hasContent ? 'Yes' : 'No'}`);
  console.log(`   Images: ${hasImages ? `Yes (${imageUrls.length})` : 'No'}`);
  console.log(`   Videos: ${hasVideos ? `Yes (${videoUrls.length})` : 'No'}`);

  try {
    const postRef = db.collection("posts").doc(id);
    const postDoc = await postRef.get();

    if (!postDoc.exists) {
      console.error(`❌ Post not found: ${id}`);
      return res.status(404).json({ success: false, message: "Post not found" });
    }

    const postData = postDoc.data()!;
    console.log(`✅ Post found: ${id}`);
    console.log(`   Original author: ${postData.authorId}`);
    console.log(`   Requesting user: ${userId}`);

    // Verify user owns the post
    if (postData.authorId !== userId) {
      console.error(`❌ Authorization failed: User ${userId} does not own post ${id}`);
      console.error(`   Post owner: ${postData.authorId}`);
      return res.status(403).json({ success: false, message: "You can only edit your own posts" });
    }

    console.log("✅ Authorization passed: User owns the post");
    console.log("🤖 Starting AI Moderation for edited post...");
    console.log("📋 Edit details:", {
      hasText: hasContent,
      imageCount: imageUrls.length,
      videoCount: videoUrls.length,
      thumbnailCount: videoThumbnailUrls.length
    });
    
    // ================================================================================================
    // CRITICAL: AI MODERATION IS ALWAYS APPLIED TO ALL CONTENT IN THE EDITED POST
    // ================================================================================================
    // When a post is edited, ALL content (text, images, videos) is re-moderated by AI, regardless
    // of what was actually changed. This ensures security and content quality.
    //
    // Examples:
    // - Post has images/videos, user adds text → ALL (text + images + videos) are moderated
    // - Post has text, user adds images → ALL (text + images) are moderated
    // - Post has text/images, user adds videos → ALL (text + images + videos) are moderated
    // - User edits only text → text is moderated (and existing images/videos if present)
    // - User edits only images → images are moderated (and existing text/videos if present)
    // - User edits only videos → videos are moderated (and existing text/images if present)
    // - User edits combination → ALL content types present are moderated
    //
    // THIS IS BY DESIGN: Every edit triggers full re-moderation of ALL content in the post.
    // ================================================================================================
    
    // Check quota status and AI availability upfront for proactive fallback
    const quotaStatus = getQuotaStatus();
    const useFallback = !genAI || quotaStatus.count >= FREE_TIER_DAILY_LIMIT;
    
    if (useFallback) {
      console.log(`⚠️  AI unavailable or quota exceeded (${quotaStatus.count}/${FREE_TIER_DAILY_LIMIT}). Using fallback moderation for all content.`);
    }
    
    // AI Moderation: Analyze text content
    // Moderates text if present in the edited post (regardless of whether text was changed)
    let textModeration: { isApproved: boolean; isRejected: boolean; isFlagged: boolean; reason?: string; confidence: number } = { isApproved: true, isRejected: false, isFlagged: false, confidence: 1.0 };
    if (hasContent) {
      console.log("📝 Analyzing text content...");
      try {
        if (useFallback) {
          console.log("   ⚠️  Using fallback text moderation (AI unavailable or quota exceeded)");
          const fallback = simpleKeywordFilter(content);
          textModeration = { ...fallback, confidence: 0.3 };
          console.log("📝 Text moderation result (fallback):", JSON.stringify(textModeration));
        } else {
          textModeration = await moderateTextContent(content);
          console.log("📝 Text moderation result:", JSON.stringify(textModeration));
        }
      } catch (error: any) {
        console.error("❌ Error during text moderation:", error.message);
        console.error("   Stack:", error.stack);
        // Use fallback on error
        const fallback = simpleKeywordFilter(content);
        textModeration = { ...fallback, confidence: 0.3 };
        console.log("📝 Using fallback text moderation:", JSON.stringify(textModeration));
      }
    } else {
      console.log("📝 No text content to moderate (post has no text)");
    }

    // AI Moderation: Analyze images
    // Moderates ALL images if present in the edited post (regardless of whether images were changed)
    let imageModerationResults: Array<{ isApproved: boolean; isRejected: boolean; isFlagged: boolean; reason?: string }> = [];
    if (hasImages) {
      console.log(`🖼️  Analyzing ${imageUrls.length} image(s)...`);
      for (let i = 0; i < imageUrls.length; i++) {
        const imageUrl = imageUrls[i];
        try {
          console.log(`   Image ${i + 1}/${imageUrls.length}: ${imageUrl.substring(0, 50)}...`);
          if (useFallback) {
            console.log(`   ⚠️  Using fallback image moderation (AI unavailable or quota exceeded)`);
            const imgMod = await fallbackImageModeration(imageUrl);
            imageModerationResults.push(imgMod);
            console.log(`   Image ${i + 1} moderation result (fallback):`, JSON.stringify(imgMod));
          } else {
            const imgMod = await moderateImageContent(imageUrl);
            imageModerationResults.push(imgMod);
            console.log(`   Image ${i + 1} moderation result:`, JSON.stringify(imgMod));
          }
        } catch (error: any) {
          console.error(`❌ Error moderating image ${i + 1}:`, error.message);
          console.error("   Stack:", error.stack);
          // Use fallback on error
          const fallback = await fallbackImageModeration(imageUrl);
          imageModerationResults.push(fallback);
          console.log(`   Image ${i + 1} using fallback moderation:`, JSON.stringify(fallback));
        }
      }
    } else {
      console.log("🖼️  No images to moderate (post has no images)");
    }

    // AI Moderation: Analyze videos (both thumbnails and video URLs)
    // Moderates ALL videos if present in the edited post (regardless of whether videos were changed)
    let videoModerationResults: Array<{ isApproved: boolean; isRejected: boolean; isFlagged: boolean; reason?: string }> = [];
    if (hasVideos || videoThumbnailUrls.length > 0) {
      console.log(`🎥 Analyzing ${videoUrls.length} video(s) with ${videoThumbnailUrls.length} thumbnail(s)...`);
      
      // Moderate each video (use thumbnail if available, otherwise use video URL)
      const videoCount = Math.max(videoUrls.length, videoThumbnailUrls.length);
      for (let i = 0; i < videoCount; i++) {
        const videoUrl = videoUrls[i] || '';
        const thumbnailUrl = videoThumbnailUrls[i] || '';
        
        try {
          console.log(`   Video ${i + 1}/${videoCount}: ${videoUrl.substring(0, 50)}...`);
          
          if (useFallback) {
            console.log(`   ⚠️  Using fallback video moderation (AI unavailable or quota exceeded)`);
            const vidMod = await fallbackVideoModeration(videoUrl, thumbnailUrl);
            videoModerationResults.push(vidMod);
            console.log(`   Video ${i + 1} moderation result (fallback):`, JSON.stringify(vidMod));
          } else {
            // Use thumbnail moderation (images are easier to moderate with AI)
            const vidMod = thumbnailUrl 
              ? await moderateImageContent(thumbnailUrl)
              : await fallbackVideoModeration(videoUrl);
            videoModerationResults.push(vidMod);
            console.log(`   Video ${i + 1} moderation result:`, JSON.stringify(vidMod));
          }
        } catch (error: any) {
          console.error(`❌ Error moderating video ${i + 1}:`, error.message);
          console.error("   Stack:", error.stack);
          // Use fallback on error
          const vidMod = await fallbackVideoModeration(videoUrl, thumbnailUrl);
          videoModerationResults.push(vidMod);
          console.log(`   Video ${i + 1} using fallback moderation:`, JSON.stringify(vidMod));
        }
      }
    } else {
      console.log("🎥 No videos to moderate (post has no videos)");
    }

    // Determine final moderation status
    const hasRejection = textModeration.isRejected ||
                        imageModerationResults.some((r: any) => r.isRejected) ||
                        videoModerationResults.some((r: any) => r.isRejected);

    const hasFlag = textModeration.isFlagged ||
                   imageModerationResults.some((r: any) => r.isFlagged) ||
                   videoModerationResults.some((r: any) => r.isFlagged);

    let status = hasRejection ? "rejected" : (hasFlag ? "pending" : "approved");
    let moderationReason = hasRejection
      ? (textModeration.isRejected ? (textModeration.reason || "Inappropriate content") :
         (imageModerationResults.find((r: any) => r.isRejected)?.reason ||
         videoModerationResults.find((r: any) => r.isRejected)?.reason || "Inappropriate content"))
      : (hasFlag ? "Flagged for manual review" : "Auto-approved by AI");

    console.log("=".repeat(70));
    console.log("📊 MODERATION SUMMARY");
    console.log("=".repeat(70));
    console.log(`Text: ${textModeration.isApproved ? '✅ Approved' : textModeration.isRejected ? '❌ Rejected' : '⚠️ Flagged'}`);
    console.log(`Images: ${imageModerationResults.length > 0 ? imageModerationResults.map((r, i) => `Image ${i+1}: ${r.isApproved ? '✅' : r.isRejected ? '❌' : '⚠️'}`).join(', ') : 'N/A'}`);
    console.log(`Videos: ${videoModerationResults.length > 0 ? videoModerationResults.map((r, i) => `Video ${i+1}: ${r.isApproved ? '✅' : r.isRejected ? '❌' : '⚠️'}`).join(', ') : 'N/A'}`);
    console.log(`Final Status: ${status.toUpperCase()}`);
    console.log(`Reason: ${moderationReason}`);
    console.log("=".repeat(70));

    // ================================================================================================
    // ADMIN PRIVILEGE: Auto-approve flagged posts (but still reject inappropriate content)
    // ================================================================================================
    let wasFlaggedButAutoApproved = false;
    const authorDoc = await db.collection("users").doc(userId).get();
    const isAdmin = authorDoc.exists && authorDoc.data()?.role === "admin";

    if (isAdmin && status === "pending") {
      // Admin post was flagged (uncertain) → auto-approve
      console.log("⚠️  Admin post was flagged by AI, but auto-approving due to admin privileges");
      wasFlaggedButAutoApproved = true;
      status = "approved";
      moderationReason = "Auto-approved (admin post was flagged by AI but approved due to admin privileges)";
    } else if (isAdmin && status === "rejected") {
      // Admin post was rejected (inappropriate) → still reject, but notify admin
      console.log("❌ Admin post was rejected by AI - inappropriate content detected");
    }

    // Handle rejected posts - delete from database
    if (status === "rejected") {
      console.log("=".repeat(70));
      console.log(`🗑️ POST REJECTED - DELETING FROM DATABASE`);
      console.log("=".repeat(70));
      console.log(`Post ID: ${id}`);
      console.log(`Reason: ${moderationReason}`);
      
      // Delete all notifications related to this post
      try {
        const notificationsSnapshot = await db.collection("notifications")
          .where("postId", "==", id)
          .get();
        
        if (!notificationsSnapshot.empty) {
          const batch = db.batch();
          notificationsSnapshot.forEach((doc) => {
            batch.delete(doc.ref);
          });
          await batch.commit();
          console.log(`✅ Deleted ${notificationsSnapshot.size} notification(s) for post ${id}`);
        }
      } catch (error: any) {
        console.error(`⚠️ Error deleting notifications for post ${id}:`, error.message);
      }

      // Delete all flags (if using subcollection)
      try {
        const flagsSnapshot = await postRef.collection("flags").get();
        if (!flagsSnapshot.empty) {
          const deleteFlags = flagsSnapshot.docs.map(doc => doc.ref.delete());
          await Promise.all(deleteFlags);
          console.log(`✅ Deleted ${flagsSnapshot.size} flag(s) for post ${id}`);
        }
      } catch (error: any) {
        console.error(`⚠️ Error deleting flags for post ${id}:`, error.message);
      }

      // Delete post document
      await postRef.delete();
      console.log(`✅ Post ${id} rejected and deleted successfully`);

      // Send notification to author
      const notificationData: any = {
        userId: userId,
        userEmail: authorEmail,
        title: "Post Rejected",
        message: `Your edited post was rejected: ${moderationReason}`,
        type: "post_rejected",
        postId: id,
        isRead: false,
        createdAt: admin.firestore.FieldValue.serverTimestamp()
      };
      
      // Remove any undefined values to prevent Firestore errors
      const cleanNotificationData = Object.fromEntries(
        Object.entries(notificationData).filter(([_, value]) => value !== undefined)
      );
      
      await db.collection("notifications").add(cleanNotificationData);
      
      return res.json({
        success: true,
        status: "rejected",
        message: "Post updated but rejected: " + moderationReason
      });
    }

    // Update post (only for approved or pending posts)
    // Note: updatedAt is ALWAYS set when editing, regardless of what was changed:
    // - Text content only
    // - Images only
    // - Videos only
    // - Any combination of text, images, and videos
    // This ensures the "edited" indicator appears for any type of edit
    console.log("💾 Updating post in database...");
    try {
      await postRef.update({
        content: content || "",
        imageUrls: imageUrls || [],
        videoUrls: videoUrls || [],
        videoThumbnailUrls: videoThumbnailUrls || [],
        status,
        moderationReason,
        moderationDetails: {
          textModeration,
          imageModeration: imageModerationResults,
          videoModeration: videoModerationResults
        },
        updatedAt: admin.firestore.FieldValue.serverTimestamp() // Always set on any edit
      });
      console.log("✅ Post updated successfully in database");
    } catch (updateError: any) {
      console.error("❌ Error updating post in database:", updateError.message);
      console.error("   Stack:", updateError.stack);
      throw updateError;
    }

    // Send notification to author based on status
    if (status === "approved") {
      if (wasFlaggedButAutoApproved) {
        // Admin post was flagged but auto-approved
        await db.collection("notifications").add({
          userId: userId,
          userEmail: authorEmail,
          title: "Post Approved (Flagged by AI)",
          message: `Your edited post was flagged by AI for review, but was auto-approved due to your admin privileges. Reason: ${moderationReason}`,
          type: "post_approved",
          postId: id,
          deepLink: `expressora://post/${id}`,
          isRead: false,
          createdAt: admin.firestore.FieldValue.serverTimestamp()
        });
      } else {
        // Normal approval (always send notification)
        await db.collection("notifications").add({
          userId: userId,
          userEmail: authorEmail,
          title: "Post Approved",
          message: "Your edited post has been approved and is now visible to the community.",
          type: "post_approved",
          postId: id,
          deepLink: `expressora://post/${id}`,
          isRead: false,
          createdAt: admin.firestore.FieldValue.serverTimestamp()
        });
      }
    } else if (status === "pending") {
      // Only regular users reach here (admin posts are auto-approved above)
      // Notify user about flagged post
      await db.collection("notifications").add({
        userId: userId,
        userEmail: authorEmail,
        title: "Post Flagged for Review",
        message: "Your edited post has been flagged for manual review. It will be reviewed by an admin shortly.",
        type: "post_flagged",
        postId: id,
        isRead: false,
        createdAt: admin.firestore.FieldValue.serverTimestamp()
      });
      
      // Also notify admins about flagged post
      const adminUsers = await db.collection("users").where("role", "==", "admin").get();
      for (const adminDoc of adminUsers.docs) {
        await db.collection("notifications").add({
          userId: adminDoc.id,
          userEmail: adminDoc.data().email,
          title: "Post Flagged",
          message: `An edited post has been flagged for review.`,
          type: "post_flagged",
          postId: id,
          deepLink: `expressora://post/${id}`,
          isRead: false,
          createdAt: admin.firestore.FieldValue.serverTimestamp()
        });
      }
    }

    console.log("=".repeat(70));
    console.log("✅ EDIT POST REQUEST COMPLETED SUCCESSFULLY");
    console.log("=".repeat(70));
    console.log(`Post ID: ${id}`);
    console.log(`Status: ${status}`);
    console.log(`Message: ${status === "approved" ? "Post updated and approved" : status === "rejected" ? "Post updated but rejected" : "Post updated and flagged for manual review"}`);
    console.log("=".repeat(70));

    return res.json({
      success: true,
      status,
      message: status === "approved" ? "Post updated and approved" :
               status === "rejected" ? "Post updated but rejected" :
               "Post updated and flagged for manual review"
    });
  } catch (error: any) {
    console.error("=".repeat(70));
    console.error("❌ ERROR EDITING POST");
    console.error("=".repeat(70));
    console.error(`Post ID: ${id}`);
    console.error(`Error Message: ${error.message}`);
    console.error(`Error Stack:`, error.stack);
    console.error(`Error Name: ${error.name}`);
    if (error.code) console.error(`Error Code: ${error.code}`);
    console.error("=".repeat(70));
    
    // Provide helpful error messages based on error type
    let errorMessage = "Failed to edit post";
    let helpfulMessage = "";
    
    if (error.message?.includes("payload") || error.message?.includes("too large") || error.message?.includes("413")) {
      errorMessage = "Request payload too large";
      helpfulMessage = "To fix this: 1) Reduce the number of images/videos attached, 2) Use smaller image sizes, or 3) Compress your media files before uploading.";
    } else if (error.message?.includes("network") || error.message?.includes("timeout") || error.message?.includes("ECONNREFUSED")) {
      errorMessage = "Network error";
      helpfulMessage = "Please check your internet connection and try again.";
    } else if (error.message?.includes("AI") || error.message?.includes("moderation")) {
      errorMessage = "AI moderation error";
      helpfulMessage = "The content moderation service is temporarily unavailable, but the post should still be updated with fallback moderation. Please try again.";
    } else {
      errorMessage = `Failed to edit post: ${error.message}`;
      helpfulMessage = "Please try again. If the problem persists, contact support.";
    }
    
    return res.status(500).json({ 
      success: false, 
      message: helpfulMessage ? `${errorMessage}. ${helpfulMessage}` : errorMessage
    });
  }
});

// DELETE /api/posts/:id - Delete user's own post
app.delete("/api/posts/:id", async (req: Request, res: Response) => {
  const { id } = req.params;
  const { userId } = req.query;

  if (!userId) {
    return res.status(400).json({ success: false, message: "User ID is required" });
  }

  try {
    const postRef = db.collection("posts").doc(id);
    const postDoc = await postRef.get();

    if (!postDoc.exists) {
      return res.status(404).json({ success: false, message: "Post not found" });
    }

    const postData = postDoc.data()!;

    // Verify user owns the post
    if (postData.authorId !== userId) {
      return res.status(403).json({ success: false, message: "You can only delete your own posts" });
    }

    console.log(`🗑️ Deleting post: ${id} by user: ${userId}`);
    
    // Delete all notifications related to this post (comments, likes, etc.)
    try {
      const notificationsSnapshot = await db.collection("notifications")
        .where("postId", "==", id)
        .get();
      
      if (!notificationsSnapshot.empty) {
        const batch = db.batch();
        notificationsSnapshot.forEach((doc) => {
          batch.delete(doc.ref);
        });
        await batch.commit();
        console.log(`✅ Deleted ${notificationsSnapshot.size} notification(s) for post ${id}`);
      }
    } catch (error: any) {
      console.error(`⚠️ Error deleting notifications for post ${id}:`, error.message);
      // Continue with post deletion even if notification deletion fails
    }

    // Delete all flags (if using subcollection)
    try {
      const flagsSnapshot = await postRef.collection("flags").get();
      if (!flagsSnapshot.empty) {
        const deleteFlags = flagsSnapshot.docs.map(doc => doc.ref.delete());
        await Promise.all(deleteFlags);
        console.log(`✅ Deleted ${flagsSnapshot.size} flag(s) for post ${id}`);
      }
    } catch (error: any) {
      console.error(`⚠️ Error deleting flags for post ${id}:`, error.message);
      // Continue with post deletion even if flag deletion fails
    }

    // Delete post document (this automatically deletes the comments array inside it)
    // Comments are stored in postData.comments array, so they will be deleted with the post
    await postRef.delete();
    console.log(`✅ Post ${id} deleted successfully (comments array automatically deleted with post)`);

    return res.json({
      success: true,
      message: "Post deleted successfully"
    });
  } catch (error: any) {
    console.error("❌ Error deleting post:", error.message);
    return res.status(500).json({ success: false, message: `Failed to delete post: ${error.message}` });
  }
});

// PUT /api/comments/:id/edit - Edit comment with AI moderation
app.put("/api/comments/:id/edit", async (req: Request, res: Response) => {
  const { id } = req.params;
  const { userId, userEmail, message, postId } = req.body;

  if (!userId || !userEmail || !message || !postId) {
    return res.status(400).json({ success: false, message: "Comment information is required" });
  }

  try {
    const postRef = db.collection("posts").doc(postId);
    const postDoc = await postRef.get();
    
    if (!postDoc.exists) {
      return res.status(404).json({ success: false, message: "Post not found" });
    }

    const postData = postDoc.data()!;
    const commentsArray = postData.comments || [];
    const postContent = postData.content || "";
    
    // Find comment in array (could be a parent comment or a reply)
    let commentIndex = -1;
    let replyIndex = -1;
    let commentData: any = null;
    let isReply = false;
    
    // First, try to find as parent comment
    commentIndex = commentsArray.findIndex((c: any) => c.id === id);
    if (commentIndex !== -1) {
      commentData = commentsArray[commentIndex];
    } else {
      // If not found, search in replies
      for (let i = 0; i < commentsArray.length; i++) {
        const comment = commentsArray[i];
        if (comment.replies && Array.isArray(comment.replies)) {
          replyIndex = comment.replies.findIndex((r: any) => r.id === id);
          if (replyIndex !== -1) {
            commentIndex = i;
            commentData = comment.replies[replyIndex];
            isReply = true;
            break;
          }
        }
      }
    }
    
    if (!commentData) {
      return res.status(404).json({ success: false, message: "Comment not found" });
    }

    // Verify user owns the comment
    if (commentData.userId !== userId) {
      return res.status(403).json({ success: false, message: "You can only edit your own comments" });
    }

    // AI Moderation for edited comment
    console.log("🤖 Moderating edited comment with AI...");
    const commentModeration = await moderateCommentContent(message, postContent);
    console.log("📝 Comment moderation result:", JSON.stringify(commentModeration));

    let commentStatus = "approved";
    let commentModerationReason = "";

    if (commentModeration.isDeleted) {
      commentStatus = "deleted";
      commentModerationReason = commentModeration.reason || "Comment is irrelevant to the post";
    } else if (commentModeration.isRejected) {
      commentStatus = "rejected";
      commentModerationReason = commentModeration.reason || "Comment contains inappropriate content";
    }

    // Update comment in array
    const updatedComments = [...commentsArray];
    const now = admin.firestore.Timestamp.now();
    const oldStatus = commentData.status;
    
    if (isReply) {
      // Update reply in nested replies array
      updatedComments[commentIndex].replies[replyIndex] = {
        ...updatedComments[commentIndex].replies[replyIndex],
      message,
      status: commentStatus,
      moderationReason: commentModerationReason,
        updatedAt: now
      };
    } else {
      // Update parent comment
      updatedComments[commentIndex] = {
        ...updatedComments[commentIndex],
        message,
        status: commentStatus,
        moderationReason: commentModerationReason,
        updatedAt: now
      };
    }

    // Update comments count if status changed
    let commentsCountChange = 0;
    if (oldStatus === "approved" && (commentStatus === "deleted" || commentStatus === "rejected")) {
      commentsCountChange = -1;
    } else if (oldStatus !== "approved" && commentStatus === "approved") {
      commentsCountChange = 1;
    }

    const updateData: any = {
      comments: updatedComments
      // DON'T update updatedAt when editing comment - only update when owner edits post content
    };
    
    if (commentsCountChange !== 0) {
      updateData.commentsCount = admin.firestore.FieldValue.increment(commentsCountChange);
    }

    await postRef.update(updateData);

    // Send notification to comment author if rejected/deleted
    if (commentStatus === "deleted" || commentStatus === "rejected") {
      await db.collection("notifications").add({
        userId: userId,
        userEmail: userEmail,
        title: commentStatus === "deleted" ? "Comment Deleted" : "Comment Rejected",
        message: `Your edited comment was ${commentStatus}: ${commentModerationReason}`,
        type: commentStatus === "deleted" ? "comment_deleted" : "comment_rejected",
        postId: postId,
        commentId: id,
        isRead: false,
        createdAt: admin.firestore.FieldValue.serverTimestamp()
      });
    }

    const updatedComment = isReply ? updatedComments[commentIndex].replies[replyIndex] : updatedComments[commentIndex];

    return res.json({
      success: true,
      comment: {
        ...updatedComment,
        updatedAt: now.toMillis()
      },
      message: commentStatus === "approved" ? "Comment updated successfully" :
               commentStatus === "deleted" ? "Comment updated but deleted: " + commentModerationReason :
               "Comment updated but rejected: " + commentModerationReason
    });
  } catch (error: any) {
    console.error("❌ Error editing comment:", error.message);
    return res.status(500).json({ success: false, message: `Failed to edit comment: ${error.message}` });
  }
});

// POST /api/comments/:id/like - Like/unlike comment
app.post("/api/comments/:id/like", async (req: Request, res: Response) => {
  const { id } = req.params;
  const { postId } = req.query;
  const { userId, userEmail, userName } = req.body;

  if (!userId || !userEmail || !postId) {
    return res.status(400).json({ success: false, message: "User information and post ID are required" });
  }

  try {
    const postRef = db.collection("posts").doc(postId as string);
    const postDoc = await postRef.get();
    
    if (!postDoc.exists) {
      return res.status(404).json({ success: false, message: "Post not found" });
    }

    const postData = postDoc.data()!;
    const commentsArray = postData.comments || [];
    
    // Find comment in array (could be a parent comment or a reply)
    let commentIndex = -1;
    let replyIndex = -1;
    let commentData: any = null;
    let isReply = false;
    
    // First, try to find as parent comment
    commentIndex = commentsArray.findIndex((c: any) => c.id === id);
    if (commentIndex !== -1) {
      commentData = commentsArray[commentIndex];
    } else {
      // If not found, search in replies
      for (let i = 0; i < commentsArray.length; i++) {
        const comment = commentsArray[i];
        if (comment.replies && Array.isArray(comment.replies)) {
          replyIndex = comment.replies.findIndex((r: any) => r.id === id);
          if (replyIndex !== -1) {
            commentIndex = i;
            commentData = comment.replies[replyIndex];
            isReply = true;
            break;
          }
        }
      }
    }
    
    if (!commentData) {
      return res.status(404).json({ success: false, message: "Comment not found" });
    }

    const likedBy = commentData.likedBy || [];
    const isLiked = likedBy.includes(userId);

    let newLikedBy: string[];
    let newLikes: number;

    if (isLiked) {
      // Unlike
      newLikedBy = likedBy.filter((uid: string) => uid !== userId);
      newLikes = Math.max(0, (commentData.likes || 0) - 1);

      // Delete notification when unliking
      if (commentData.userId !== userId) {
        try {
          console.log(`🗑️  Deleting like notification for comment ${id}, liker: ${userId}, author: ${commentData.userId}`);
          const notificationsSnapshot = await db.collection("notifications")
            .where("userId", "==", commentData.userId)
            .where("type", "==", "comment_liked")
            .where("postId", "==", postId as string)
            .where("commentId", "==", id)
            .where("likerId", "==", userId)
            .get();
          
          if (notificationsSnapshot.empty) {
            console.log(`⚠️  No notification found to delete (comment ${id}, liker: ${userId})`);
          } else {
            const batch = db.batch();
            let deletedCount = 0;
            notificationsSnapshot.forEach((doc) => {
              batch.delete(doc.ref);
              deletedCount++;
            });
            await batch.commit();
            console.log(`✅ Deleted ${deletedCount} notification(s) for unliked comment ${id}`);
          }
        } catch (e) {
          console.error("❌ Error deleting unlike notification:", e);
        }
      }
    } else {
      // Like
      newLikedBy = [...likedBy, userId];
      newLikes = (commentData.likes || 0) + 1;

      // Send notification to comment author
      if (commentData.userId !== userId) {
        // Get userName (firstname + lastname) from request or Firestore
        // Priority: userName from request > Firestore firstname+lastname > email
        let likerName = null;
        
        // First, try to use userName from request body
        if (userName && typeof userName === 'string' && userName.trim().length > 0) {
          likerName = userName.trim();
          console.log(`✅ Using userName from request (comment like): "${likerName}"`);
        } else {
          // If not provided, fetch from Firestore
          try {
            const userDoc = await db.collection("users").doc(userId).get();
            if (userDoc.exists) {
              const userData = userDoc.data()!;
              const firstName = userData.firstName || "";
              const lastName = userData.lastName || "";
              likerName = `${firstName} ${lastName}`.trim();
              console.log(`✅ Fetched userName from Firestore (comment like): "${likerName}"`);
              // Only fallback to email if no firstname/lastname
              if (!likerName) {
                likerName = userEmail.split("@")[0] || userEmail;
                console.log(`⚠️  No firstname/lastname, using email prefix: "${likerName}"`);
              }
            } else {
              likerName = userEmail.split("@")[0] || userEmail;
              console.log(`⚠️  User not found in Firestore, using email prefix: "${likerName}"`);
            }
          } catch (e) {
            likerName = userEmail.split("@")[0] || userEmail;
            console.log(`⚠️  Error fetching user, using email prefix: "${likerName}"`);
          }
        }
        
        // Ensure we have a valid name (should never be null at this point, but just in case)
        if (!likerName) {
          likerName = userEmail.split("@")[0] || userEmail;
        }

        // Fetch profile picture URL from Firestore
        let triggeredByProfileUrl = "";
        try {
          const userDoc = await db.collection("users").doc(userId).get();
          if (userDoc.exists) {
            const userData = userDoc.data()!;
            triggeredByProfileUrl = userData.profile || userData.profilePicture || "";
          }
        } catch (e) {
          console.log(`⚠️  Error fetching profile picture for user ${userId}:`, e);
        }

        await db.collection("notifications").add({
          userId: commentData.userId,
          userEmail: commentData.userEmail,
          title: "Comment Liked",
          message: `${likerName} liked your comment`, // Always use name (firstname + lastname)
          type: "comment_liked",
          postId: postId as string,
          commentId: id,
          likerId: userId, // Store liker's userId to identify notification for deletion
          triggeredByUserId: userId, // The liker's ID for profile picture
          triggeredByProfileUrl: triggeredByProfileUrl, // Profile picture URL
          deepLink: `expressora://post/${postId}#comment-${id}`,
          isRead: false,
          createdAt: admin.firestore.FieldValue.serverTimestamp()
        });
      }
    }

    // Update comment in array
    const updatedComments = [...commentsArray];
    const now = admin.firestore.Timestamp.now();
    
    if (isReply) {
      // Update reply in nested replies array
      updatedComments[commentIndex].replies[replyIndex] = {
        ...updatedComments[commentIndex].replies[replyIndex],
      likes: newLikes,
      likedBy: newLikedBy,
        updatedAt: now
      };
    } else {
      // Update parent comment
      updatedComments[commentIndex] = {
        ...updatedComments[commentIndex],
        likes: newLikes,
        likedBy: newLikedBy,
        updatedAt: now
      };
    }

    // DON'T update updatedAt when liking/unliking comment - only update when owner edits content
    await postRef.update({
      comments: updatedComments
    });

    return res.json({
      success: true,
      isLiked: !isLiked,
      likes: newLikes
    });
  } catch (error: any) {
    console.error("❌ Error liking comment:", error.message);
    return res.status(500).json({ success: false, message: `Failed to like comment: ${error.message}` });
  }
});

// POST /api/comments/:id/reply - Reply to comment with AI moderation
app.post("/api/comments/:id/reply", async (req: Request, res: Response) => {
  const { id } = req.params;
  const { postId } = req.query;
  const { userId, userEmail, userName, message } = req.body;

  if (!userId || !userEmail || !userName || !message || !postId) {
    return res.status(400).json({ success: false, message: "Reply information is required" });
  }

  try {
    const postRef = db.collection("posts").doc(postId as string);
    const postDoc = await postRef.get();
    
    if (!postDoc.exists) {
      return res.status(404).json({ success: false, message: "Post not found" });
    }

    const postData = postDoc.data()!;
    const commentsArray = postData.comments || [];
    
    // Find parent comment in array
    const parentCommentIndex = commentsArray.findIndex((c: any) => c.id === id);
    if (parentCommentIndex === -1) {
      return res.status(404).json({ success: false, message: "Parent comment not found" });
    }

    const parentCommentData = commentsArray[parentCommentIndex];
    const postContent = postData.content || "";

    // AI Moderation for reply
    console.log("🤖 Moderating reply with AI...");
    const commentModeration = await moderateCommentContent(message, postContent);
    console.log("📝 Reply moderation result:", JSON.stringify(commentModeration));

    let commentStatus = "approved";
    let commentModerationReason = "";

    if (commentModeration.isDeleted) {
      commentStatus = "deleted";
      commentModerationReason = commentModeration.reason || "Reply is irrelevant to the post";
    } else if (commentModeration.isRejected) {
      commentStatus = "rejected";
      commentModerationReason = commentModeration.reason || "Reply contains inappropriate content";
    }

    // Create reply object (nested in comment's replies array)
    const replyId = db.collection("_temp").doc().id; // Generate unique ID
    const now = admin.firestore.Timestamp.now();
    const replyData = {
      id: replyId,
      postId: postId as string,
      userId,
      userEmail,
      userName, // firstname + lastname
      message,
      likes: 0,
      likedBy: [],
      status: commentStatus,
      moderationReason: commentModerationReason,
      createdAt: now,
      updatedAt: now
    };

    // Update parent comment's replies array and save entire comments array back
    const updatedComments = [...commentsArray];
    if (!updatedComments[parentCommentIndex].replies) {
      updatedComments[parentCommentIndex].replies = [];
    }
    
    if (commentStatus === "approved") {
      // Check for duplicate reply (same user, same message within last 30 seconds)
      // This prevents accidental double submissions
      const parentReplies = updatedComments[parentCommentIndex].replies || [];
      const thirtySecondsAgo = admin.firestore.Timestamp.fromMillis(Date.now() - 30000);
      const hasDuplicate = parentReplies.some((reply: any) => {
        const replyCreatedAt = reply.createdAt?.toMillis ? reply.createdAt.toMillis() :
                             (reply.createdAt?._seconds ? reply.createdAt._seconds * 1000 : 0);
        const replyTime = replyCreatedAt;
        const isRecent = replyTime > thirtySecondsAgo.toMillis();
        return reply.userId === userId &&
               reply.message === message &&
               isRecent;
      });
      
      if (hasDuplicate) {
        return res.status(400).json({ 
          success: false, 
          message: "Duplicate reply detected. Please wait a moment before replying again." 
        });
      }
      
      updatedComments[parentCommentIndex].replies.push(replyData);
      
      await postRef.update({
        comments: updatedComments,
        commentsCount: admin.firestore.FieldValue.increment(1)
        // DON'T update updatedAt when adding reply - only update when owner edits content
      });

      // Get ALL unique users who commented on this post (including replies)
      // This includes: post author, all comment authors, and all reply authors
      const allCommenters = new Set<string>();
      
      // Add post author
      if (postData.authorId) {
        allCommenters.add(postData.authorId);
      }
      
      // Add all comment authors and reply authors
      commentsArray.forEach((comment: any) => {
        if (comment.userId && comment.status === "approved") {
          allCommenters.add(comment.userId);
        }
        // Add all reply authors
        if (comment.replies && Array.isArray(comment.replies)) {
          comment.replies.forEach((reply: any) => {
            if (reply.userId && reply.status === "approved") {
              allCommenters.add(reply.userId);
            }
          });
        }
      });
      
      // Remove the current user (person replying) from notification list
      allCommenters.delete(userId);
      
      // Fetch profile picture URL for reply author
      let triggeredByProfileUrl = "";
      try {
        const userDoc = await db.collection("users").doc(userId).get();
        if (userDoc.exists) {
          const userData = userDoc.data()!;
          triggeredByProfileUrl = userData.profile || userData.profilePicture || "";
        }
      } catch (e) {
        console.log(`⚠️  Error fetching profile picture for user ${userId}:`, e);
      }
      
      // Send notification to ALL commenters on the post
      const notificationPromises = Array.from(allCommenters).map(async (commenterId: string) => {
        try {
          // Get commenter's email from Firestore
          const commenterDoc = await db.collection("users").doc(commenterId).get();
          if (commenterDoc.exists) {
            const commenterData = commenterDoc.data()!;
            const commenterEmail = commenterData.email || "";
            
        await db.collection("notifications").add({
              userId: commenterId,
              userEmail: commenterEmail,
          title: "New Reply",
              message: `${userName} replied to a comment on a post you commented on`,
          type: "comment_replied",
          postId: postId as string,
          commentId: id,
              replyId: replyId,
          triggeredByUserId: userId, // The reply author's ID
          triggeredByProfileUrl: triggeredByProfileUrl, // Profile picture URL
          deepLink: `expressora://post/${postId}#comment-${id}`,
          isRead: false,
          createdAt: admin.firestore.FieldValue.serverTimestamp()
        });
            console.log(`✅ Sent reply notification to commenter: ${commenterId}`);
          }
        } catch (error: any) {
          console.error(`❌ Error sending notification to commenter ${commenterId}:`, error.message);
        }
      });
      
      await Promise.all(notificationPromises);
      console.log(`✅ Sent reply notifications to ${allCommenters.size} commenter(s) on post ${postId}`);
    } else {
      // Send notification to reply author about rejection/deletion
      await db.collection("notifications").add({
        userId: userId,
        userEmail: userEmail,
        title: commentStatus === "deleted" ? "Reply Deleted" : "Reply Rejected",
        message: `Your reply was ${commentStatus}: ${commentModerationReason}`,
        type: commentStatus === "deleted" ? "comment_deleted" : "comment_rejected",
        postId: postId as string,
        commentId: replyId,
        isRead: false,
        createdAt: admin.firestore.FieldValue.serverTimestamp()
      });
    }

    return res.json({
      success: true,
      comment: {
        ...replyData,
        createdAt: now.toMillis(),
        updatedAt: now.toMillis(),
        status: commentStatus,
        moderationReason: commentModerationReason
      },
      message: commentStatus === "approved" ? "Reply posted successfully" :
               commentStatus === "deleted" ? "Reply deleted: " + commentModerationReason :
               "Reply rejected: " + commentModerationReason
    });
  } catch (error: any) {
    console.error("❌ Error replying to comment:", error.message);
    return res.status(500).json({ success: false, message: `Failed to reply to comment: ${error.message}` });
  }
});

// DELETE /api/comments/:id - Delete user's own comment
app.delete("/api/comments/:id", async (req: Request, res: Response) => {
  const { id } = req.params;
  const { userId, postId } = req.query;

  if (!userId || !postId) {
    return res.status(400).json({ success: false, message: "User ID and Post ID are required" });
  }

  try {
    const postRef = db.collection("posts").doc(postId as string);
    const postDoc = await postRef.get();
    
    if (!postDoc.exists) {
      return res.status(404).json({ success: false, message: "Post not found" });
    }

    const postData = postDoc.data()!;
    const commentsArray = postData.comments || [];
    
    console.log(`🔍 Deleting comment: ${id} from post: ${postId}`);
    console.log(`📝 Total comments in post: ${commentsArray.length}`);
    
    // Find comment in array (could be a parent comment or a reply)
    let commentIndex = -1;
    let replyIndex = -1;
    let commentData: any = null;
    let isReply = false;
    
    // First, try to find as parent comment (exact match like edit endpoint)
    const searchId = String(id).trim();
    commentIndex = commentsArray.findIndex((c: any) => {
      // Try exact match first (like edit endpoint)
      if (c.id === id) return true;
      // Fallback to string comparison with trim
      const commentId = String(c.id || "").trim();
      return commentId === searchId;
    });
    if (commentIndex !== -1) {
      commentData = commentsArray[commentIndex];
      console.log(`✅ Found comment as parent comment at index: ${commentIndex}, comment ID: ${commentData.id}`);
    } else {
      // If not found, search in replies
      console.log(`🔍 Searching in replies...`);
      for (let i = 0; i < commentsArray.length; i++) {
        const comment = commentsArray[i];
        if (comment.replies && Array.isArray(comment.replies)) {
          replyIndex = comment.replies.findIndex((r: any) => {
            // Try exact match first (like edit endpoint)
            if (r.id === id) return true;
            // Fallback to string comparison with trim
            const replyId = String(r.id || "").trim();
            return replyId === searchId;
          });
          if (replyIndex !== -1) {
            commentIndex = i;
            commentData = comment.replies[replyIndex];
            isReply = true;
            console.log(`✅ Found comment as reply at parent index: ${i}, reply index: ${replyIndex}, reply ID: ${commentData.id}`);
            break;
          }
        }
      }
    }
    
    if (!commentData) {
      console.error(`❌ Comment not found. Searching for ID: "${searchId}"`);
      console.log(`📝 Total comments: ${commentsArray.length}`);
      console.log(`📝 Available parent comment IDs:`, commentsArray.map((c: any, idx: number) => ({ 
        index: idx, 
        id: String(c.id || "").trim(), 
        userId: c.userId,
        message: (c.message || "").substring(0, 50) 
      })));
      // Also log reply IDs
      commentsArray.forEach((c: any, idx: number) => {
        if (c.replies && Array.isArray(c.replies) && c.replies.length > 0) {
          console.log(`   Comment ${idx} (${c.id}) has ${c.replies.length} replies:`, 
            c.replies.map((r: any, rIdx: number) => ({ 
              replyIndex: rIdx, 
              id: String(r.id || "").trim(), 
              userId: r.userId 
            })));
        }
      });
      return res.status(404).json({ 
        success: false, 
        message: `Comment not found. Comment ID: ${searchId}. Please check the comment ID and try again.` 
      });
    }

    // Verify user owns the comment
    if (commentData.userId !== userId) {
      return res.status(403).json({ success: false, message: "You can only delete your own comments" });
    }

    // Delete notifications related to this comment when comment is deleted
    try {
      console.log(`🗑️  Deleting notifications for comment ${id} on post ${postId}...`);
      const notificationsSnapshot = await db.collection("notifications")
        .where("postId", "==", postId as string)
        .where("commentId", "==", id)
        .get();
      
      if (!notificationsSnapshot.empty) {
        const batch = db.batch();
        let deletedCount = 0;
        notificationsSnapshot.forEach((doc) => {
          batch.delete(doc.ref);
          deletedCount++;
        });
        await batch.commit();
        console.log(`✅ Deleted ${deletedCount} notification(s) for comment ${id}`);
      } else {
        console.log(`ℹ️  No notifications found for comment ${id}`);
      }
    } catch (error: any) {
      console.error(`⚠️ Error deleting notifications for comment ${id}:`, error.message);
      // Continue with comment deletion even if notification deletion fails
    }

    // Remove comment from array using transaction (same approach as edit)
    await db.runTransaction(async (transaction) => {
      const postDoc = await transaction.get(postRef);
      if (!postDoc.exists) {
        throw new Error("Post not found");
      }
      
      const currentData = postDoc.data()!;
      const currentComments = currentData.comments || [];
      
      // Find comment again in transaction (use same search logic as before)
      let foundIndex = -1;
      let foundReplyIndex = -1;
      let foundComment: any = null;
      let isReplyComment = false;
      
      // Search for comment (same logic as initial search, matching edit endpoint)
      foundIndex = currentComments.findIndex((c: any) => {
        // Try exact match first (like edit endpoint)
        if (c.id === id) return true;
        // Fallback to string comparison with trim
        const commentId = String(c.id || "").trim();
        return commentId === searchId;
      });
      
      if (foundIndex !== -1) {
        foundComment = currentComments[foundIndex];
        if (foundComment.userId !== userId) {
          throw new Error("You can only delete your own comments");
        }
      } else {
        // Search in replies
        for (let i = 0; i < currentComments.length; i++) {
          const comment = currentComments[i];
          if (comment.replies && Array.isArray(comment.replies)) {
            foundReplyIndex = comment.replies.findIndex((r: any) => {
              // Try exact match first (like edit endpoint)
              if (r.id === id) return true;
              // Fallback to string comparison with trim
              const replyId = String(r.id || "").trim();
              return replyId === searchId;
            });
            if (foundReplyIndex !== -1) {
              foundIndex = i;
              foundComment = comment.replies[foundReplyIndex];
              isReplyComment = true;
              if (foundComment.userId !== userId) {
                throw new Error("You can only delete your own comments");
              }
              break;
            }
          }
        }
      }
      
      if (!foundComment) {
        throw new Error(`Comment not found: ${searchId}`);
      }
      
      // Create updated comments array
      const updatedComments = [...currentComments];
      
      if (isReplyComment) {
        // Remove reply from nested replies array
        const parentComment = updatedComments[foundIndex];
        if (parentComment.replies && Array.isArray(parentComment.replies)) {
          updatedComments[foundIndex] = {
            ...parentComment,
            replies: parentComment.replies.filter((_: any, idx: number) => idx !== foundReplyIndex)
          };
          console.log(`✅ Removed reply at index ${foundReplyIndex} from parent comment ${foundIndex}`);
        }
      } else {
        // Remove parent comment
        updatedComments.splice(foundIndex, 1);
        console.log(`✅ Removed parent comment at index ${foundIndex}`);
      }
      
      // Prepare update data
      const updateData: any = {
        comments: updatedComments
        // DON'T update updatedAt when deleting comment - only update when owner edits content
      };
      
      // Decrease post comments count if comment was approved
      if (foundComment.status === "approved") {
        updateData.commentsCount = admin.firestore.FieldValue.increment(-1);
        console.log(`📉 Decrementing comments count (comment was approved)`);
      }
      
      // Update post document
      transaction.update(postRef, updateData);
      console.log(`✅ Transaction prepared: ${updatedComments.length} comments remaining`);
    });

    console.log(`✅ Comment ${searchId} deleted successfully`);
    return res.json({
      success: true,
      message: "Comment deleted successfully"
    });
  } catch (error: any) {
    console.error("❌ Error deleting comment:", error.message);
    return res.status(500).json({ success: false, message: `Failed to delete comment: ${error.message}` });
  }
});

console.log("✅ Community Posts API enabled: /api/posts/*");

app.listen(PORT, "0.0.0.0", () => {
  console.log(`🚀 Expressora Server running at http://localhost:${PORT}`);
  if (genAI) {
    console.log(`✅ AI features enabled. Test API key: http://localhost:${PORT}/test-gemini`);
  } else {
    console.log(`⚠️  AI features disabled. Add GEMINI_API_KEY to .env file.`);
  }
  if (YOUTUBE_API_KEY) {
    console.log(`✅ YouTube API enabled. Test: http://localhost:${PORT}/youtube/videos?channelId=UCuzuc0P8L1fVIeeZrNLnkQA&maxResults=5`);
  } else {
    console.log(`⚠️  YouTube API disabled. Add YOUTUBE_API_KEY to .env file.`);
  }
});