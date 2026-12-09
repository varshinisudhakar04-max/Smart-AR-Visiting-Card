/**
 * Parses raw OCR text into structured visiting-card fields.
 * Ported from app/src/main/java/com/smartar/visitingcard/ocr/CardParser.java.
 */
(function (global) {
  const EMAIL_RE = /[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}/;
  const URL_RE = /\b((?:https?:\/\/)?(?:www\.)?[a-z0-9-]+(?:\.[a-z0-9-]+)+(?:\/[a-z0-9._~:/?#[\]@!$&'()*+,;=%-]*)?)\b/i;
  const PHONE_RE = /(?:\+?\d{1,4}[\s.-]?)?(?:\(?\d{2,5}\)?[\s.-]?)?\d{3,5}[\s.-]?\d{3,5}/g;
  const LINKEDIN_RE = /(?:https?:\/\/)?(?:www\.)?linkedin\.com\/(?:in|company)\/[A-Za-z0-9_.\-/]+/i;
  const INSTAGRAM_RE = /(?:https?:\/\/)?(?:www\.)?(?:instagram\.com|instagr\.am)\/[A-Za-z0-9_.-]+/i;
  const FACEBOOK_RE = /(?:https?:\/\/)?(?:www\.)?(?:facebook\.com|fb\.com)\/[A-Za-z0-9_.\-/]+/i;
  const WHATSAPP_URL_RE = /(?:https?:\/\/)?(?:wa\.me|api\.whatsapp\.com\/send\?phone=)[0-9+]+/i;

  const DESIGNATION_KEYWORDS = [
    "ceo", "cto", "cfo", "coo", "cmo", "cio", "founder", "co-founder", "cofounder",
    "director", "managing director", "manager", "assistant manager", "project manager",
    "product manager", "engineer", "software engineer", "developer", "architect",
    "consultant", "designer", "ui/ux", "analyst", "team lead", "tech lead", "lead",
    "head of", "president", "vice president", "vp", "partner", "executive",
    "specialist", "coordinator", "officer", "professor", "lecturer", "doctor", "dr.",
    "advocate", "chartered accountant", "intern", "sales", "marketing", "hr",
    "human resources", "business development", "proprietor", "owner", "representative"
  ];

  const COMPANY_KEYWORDS = [
    "pvt", "ltd", "limited", "llc", "inc", "corp", "corporation", "solutions",
    "technologies", "technology", "tech", "systems", "services", "labs", "studio",
    "studios", "enterprises", "enterprise", "consulting", "consultancy", "group",
    "global", "digital", "software", "infotech", "works", "agency", "associates",
    "ventures", "industries", "innovations", "media", "logistics", "builders",
    "academy", "institute", "university", "college", "hospital", "clinic", "bank"
  ];

  const ADDRESS_KEYWORDS = [
    "floor", "flr", "suite", "ste", "bldg", "building", "tower", "towers", "park",
    "road", "rd", "street", "st.", "avenue", "ave", "lane", "sector", "phase",
    "block", "plot", "nagar", "layout", "colony", "complex", "plaza", "mall",
    "wing", "opp", "opposite", "near", "circle", "cross", "main", "pin", "pincode",
    "zip", "dist", "district", "state", "india", "usa", "uk", "bengaluru", "bangalore",
    "mumbai", "delhi", "hyderabad", "chennai", "pune", "kolkata", "ahmedabad",
    "noida", "gurgaon", "gurugram", "jaipur", "kochi", "chandigarh", "san francisco"
  ];

  function ensureHttp(url) {
    if (!url) return "";
    const trimmed = url.trim().replace(/[.,;)\]]+$/, "");
    if (/^https?:\/\//i.test(trimmed)) return trimmed;
    return "https://" + trimmed;
  }

  function hasKeyword(lower, list) {
    return list.some((kw) => lower.includes(kw));
  }

  function normalizePhoneDigits(str) {
    return str.replace(/[^\d+]/g, "");
  }

  function parse(rawText) {
    const card = {
      id: "",
      fullName: "",
      designation: "",
      company: "",
      phone: "",
      email: "",
      website: "",
      address: "",
      whatsapp: "",
      linkedin: "",
      instagram: "",
      facebook: "",
      rawOcrText: (rawText || "").trim()
    };

    if (!card.rawOcrText) return card;

    const lines = card.rawOcrText
      .split(/\r?\n/)
      .map((l) => l.trim().replace(/\s+/g, " "))
      .filter(Boolean);

    const addressCandidates = [];
    const generalCandidates = [];

    for (const line of lines) {
      const lower = line.toLowerCase();
      let consumed = false;

      const emailMatch = line.match(EMAIL_RE);
      if (emailMatch) {
        if (!card.email) card.email = emailMatch[0].toLowerCase();
        consumed = true;
      }

      const liMatch = line.match(LINKEDIN_RE);
      if (liMatch) {
        card.linkedin = ensureHttp(liMatch[0]);
        consumed = true;
      }

      const igMatch = line.match(INSTAGRAM_RE);
      if (igMatch) {
        card.instagram = ensureHttp(igMatch[0]);
        consumed = true;
      } else if (/^(?:ig|instagram)\s*[:\-]\s*/i.test(line)) {
        const handle = line.replace(/^(?:ig|instagram)\s*[:\-]\s*/i, "").replace(/^@/, "").trim();
        if (handle) card.instagram = `https://instagram.com/${handle}`;
        consumed = true;
      }

      const fbMatch = line.match(FACEBOOK_RE);
      if (fbMatch) {
        card.facebook = ensureHttp(fbMatch[0]);
        consumed = true;
      }

      const waMatch = line.match(WHATSAPP_URL_RE);
      if (waMatch) {
        card.whatsapp = ensureHttp(waMatch[0]);
        consumed = true;
      }

      // Website (skip if it's email domain or already matched social)
      if (!consumed) {
        const urlMatch = line.match(URL_RE);
        if (urlMatch && !line.includes("@")) {
          const candidate = ensureHttp(urlMatch[1]);
          if (!/linkedin\.com|instagram\.com|facebook\.com|fb\.com|wa\.me/i.test(candidate)) {
            if (!card.website) card.website = candidate;
            consumed = true;
          }
        }
      }

      // Phone / WhatsApp
      const phoneMatches = line.match(PHONE_RE);
      if (phoneMatches) {
        for (const pm of phoneMatches) {
          const digits = pm.replace(/\D/g, "");
          if (digits.length >= 7 && digits.length <= 15) {
            if (lower.includes("whatsapp") || lower.includes("wa:")) {
              if (!card.whatsapp) card.whatsapp = pm.trim();
            } else if (!card.phone) {
              card.phone = pm.trim();
            }
            consumed = true;
          }
        }
      }

      if (!consumed) {
        if (hasKeyword(lower, ADDRESS_KEYWORDS) || /\b\d{5,6}\b/.test(line)) {
          addressCandidates.push(line);
        } else {
          generalCandidates.push(line);
        }
      }
    }

    if (!card.whatsapp && card.phone) {
      card.whatsapp = card.phone;
    }

    if (addressCandidates.length) {
      card.address = addressCandidates.join(", ");
    }

    // Assign Name, Designation, Company from remaining candidates
    for (const line of generalCandidates) {
      const lower = line.toLowerCase();
      if (!card.designation && hasKeyword(lower, DESIGNATION_KEYWORDS)) {
        card.designation = line;
      } else if (!card.company && hasKeyword(lower, COMPANY_KEYWORDS)) {
        card.company = line;
      } else if (!card.fullName) {
        card.fullName = line;
      } else if (!card.designation) {
        card.designation = line;
      } else if (!card.company) {
        card.company = line;
      }
    }

    if (!card.fullName && card.company) {
      card.fullName = card.company;
    }

    return card;
  }

  function formatWhatsAppUrl(value) {
    if (!value) return "";
    if (/^https?:\/\//i.test(value)) return value;
    const digits = normalizePhoneDigits(value).replace(/^\+/, "");
    return digits ? `https://wa.me/${digits}` : "";
  }

  global.CardParser = { parse, ensureHttp, formatWhatsAppUrl };
})(window);
