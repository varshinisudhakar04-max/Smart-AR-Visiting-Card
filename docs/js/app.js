(function () {
  const STORAGE_KEY = "smart_ar_visiting_cards_v1";

  const SAMPLES = {
    alex: {
      image: "./assets/alex_johnson_card.png",
      text: [
        "Alex Johnson",
        "Software Developer",
        "Tech Solutions",
        "+1 555 010 1234",
        "alex@example.com",
        "https://example.com/",
        "https://linkedin.com/",
        "https://instagram.com/",
        "https://facebook.com/"
      ].join("\n")
    },
    aarav: {
      text: [
        "Aarav Mehta",
        "Senior Solutions Architect",
        "NovaPulse Technologies Pvt. Ltd.",
        "M: +91 98765 43210",
        "WhatsApp: +91 98765 43210",
        "aarav.mehta@novapulse.io",
        "www.novapulse.io",
        "4th Floor, Orion Tech Park, MG Road, Bengaluru 560001",
        "linkedin.com/in/aaravmehta",
        "IG: @aarav.tech",
        "fb.com/novapulsetech"
      ].join("\n")
    },
    priya: {
      text: [
        "Priya Nair",
        "Lead UI/UX Designer",
        "PixelCraft Studio LLP",
        "Tel: +1 (415) 555-0192",
        "priya@pixelcraftstudio.com",
        "pixelcraftstudio.com",
        "Suite 210, Market Street, San Francisco, CA 94105",
        "linkedin.com/in/priyanair-ux",
        "Instagram: priya.designs"
      ].join("\n")
    },
    rohan: {
      text: [
        "Dr. Rohan Kulkarni",
        "Professor & Head of Department",
        "Apex Institute of Engineering",
        "+91 98220 11223",
        "rohan.kulkarni@apexedu.org",
        "www.apexedu.org",
        "Sector 12, Innovation Campus, Pune 411001"
      ].join("\n")
    }
  };

  let currentCard = null;
  let cameraStream = null;
  let backdropDataUrl = "";

  const $ = (sel) => document.querySelector(sel);
  const $$ = (sel) => Array.from(document.querySelectorAll(sel));

  function showToast(msg) {
    const toast = $("#toast");
    toast.textContent = msg;
    toast.classList.add("show");
    clearTimeout(showToast._timer);
    showToast._timer = setTimeout(() => toast.classList.remove("show"), 2600);
  }

  function switchView(name) {
    $$(".view").forEach((v) => v.classList.remove("active"));
    const target = $(`#view-${name}`);
    if (target) target.classList.add("active");

    $$(".nav-btn").forEach((b) => {
      b.classList.toggle("active", b.dataset.nav === name);
    });

    if (name === "saved") renderSavedCards();
  }

  function loadSavedCards() {
    try {
      return JSON.parse(localStorage.getItem(STORAGE_KEY) || "[]");
    } catch {
      return [];
    }
  }

  function persistSavedCards(cards) {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(cards));
    updateSavedBadge(cards.length);
  }

  function updateSavedBadge(count) {
    $("#savedCountBadge").textContent = String(count);
  }

  async function startCamera() {
    if (!navigator.mediaDevices?.getUserMedia) {
      showToast("Camera API unavailable in this browser. Please upload an image.");
      return;
    }
    try {
      cameraStream = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: { ideal: "environment" } },
        audio: false
      });
      const video = $("#cameraVideo");
      video.srcObject = cameraStream;
      video.hidden = false;
      $("#previewImage").hidden = true;
      $("#cameraPlaceholder").hidden = true;
      $("#btnCaptureScan").disabled = false;
      $("#btnScanUploaded").hidden = true;
      $("#btnToggleCamera").textContent = "Stop Camera";
    } catch (err) {
      showToast("Camera permission denied or unavailable.");
    }
  }

  function stopCamera() {
    if (cameraStream) {
      cameraStream.getTracks().forEach((t) => t.stop());
      cameraStream = null;
    }
    $("#cameraVideo").srcObject = null;
    $("#btnCaptureScan").disabled = true;
    $("#btnToggleCamera").textContent = "Start Camera";
    if ($("#previewImage").hidden) {
      $("#cameraPlaceholder").hidden = false;
    }
  }

  async function runOcrOnSource(imageSource) {
    const statusBox = $("#ocrStatusBox");
    const statusText = $("#ocrStatusText");
    const pctText = $("#ocrProgressPct");
    const bar = $("#ocrProgressBar");

    statusBox.hidden = false;
    statusText.textContent = "Loading OCR engine...";
    pctText.textContent = "0%";
    bar.style.width = "0%";

    if (!window.Tesseract) {
      showToast("OCR engine unavailable offline. Opening manual entry.");
      openEditCard({ fullName: "", rawOcrText: "" });
      statusBox.hidden = true;
      return;
    }

    try {
      const result = await window.Tesseract.recognize(imageSource, "eng", {
        logger: (m) => {
          if (m.status) statusText.textContent = m.status;
          if (typeof m.progress === "number") {
            const pct = Math.round(m.progress * 100);
            pctText.textContent = `${pct}%`;
            bar.style.width = `${pct}%`;
          }
        }
      });

      const rawText = result?.data?.text || "";
      const parsed = window.CardParser.parse(rawText);
      statusBox.hidden = true;

      if (!rawText.trim()) {
        showToast("No text detected. Try a clearer image or enter manually.");
        openEditCard(parsed);
        return;
      }

      openArDisplay(parsed);
      showToast("Card scanned & parsed!");
    } catch (err) {
      statusBox.hidden = true;
      showToast("OCR failed. Opening manual entry.");
      openEditCard({ fullName: "", rawOcrText: "" });
    }
  }

  function captureVideoAndScan() {
    const video = $("#cameraVideo");
    const canvas = $("#captureCanvas");
    if (!video.videoWidth) return;
    canvas.width = video.videoWidth;
    canvas.height = video.videoHeight;
    canvas.getContext("2d").drawImage(video, 0, 0);
    backdropDataUrl = canvas.toDataURL("image/png");
    runOcrOnSource(backdropDataUrl);
  }

  function setPillLink(el, href) {
    if (href) {
      el.href = href;
      el.classList.remove("disabled");
    } else {
      el.removeAttribute("href");
      el.classList.add("disabled");
    }
  }

  function openArDisplay(card) {
    currentCard = { ...card };
    const initials = (card.fullName || "AR")
      .split(/\s+/)
      .slice(0, 2)
      .map((s) => s[0]?.toUpperCase() || "")
      .join("") || "AR";

    $("#arAvatar").textContent = initials;
    $("#arName").textContent = card.fullName || "Unnamed Contact";
    $("#arDesignation").textContent = card.designation || "Role not specified";
    $("#arCompany").textContent = card.company || "Company not specified";

    const phoneEl = $("#arPhone");
    phoneEl.textContent = card.phone || "—";
    phoneEl.href = card.phone ? `tel:${card.phone.replace(/\s+/g, "")}` : "#";

    const emailEl = $("#arEmail");
    emailEl.textContent = card.email || "—";
    emailEl.href = card.email ? `mailto:${card.email}` : "#";

    const webUrl = window.CardParser.ensureHttp(card.website);
    const webEl = $("#arWebsite");
    webEl.textContent = card.website || "—";
    webEl.href = webUrl || "#";

    $("#arAddress").textContent = card.address || "—";

    setPillLink($("#actCall"), card.phone ? `tel:${card.phone.replace(/\s+/g, "")}` : "");
    setPillLink($("#actEmail"), card.email ? `mailto:${card.email}` : "");
    setPillLink($("#actWhatsapp"), window.CardParser.formatWhatsAppUrl(card.whatsapp || card.phone));
    setPillLink($("#actWebsite"), webUrl);
    setPillLink($("#actLinkedin"), window.CardParser.ensureHttp(card.linkedin));
    setPillLink($("#actInstagram"), card.instagram ? (card.instagram.startsWith("http") ? card.instagram : `https://instagram.com/${card.instagram.replace(/^@/, "")}`) : "");
    setPillLink($("#actFacebook"), window.CardParser.ensureHttp(card.facebook));

    const bgVideo = $("#arBgVideo");
    const bgImg = $("#arBgImage");
    if (cameraStream) {
      bgVideo.srcObject = cameraStream;
      bgVideo.hidden = false;
      bgImg.hidden = true;
    } else if (backdropDataUrl) {
      bgImg.src = backdropDataUrl;
      bgImg.hidden = false;
      bgVideo.hidden = true;
    } else {
      bgVideo.hidden = true;
      bgImg.hidden = true;
    }

    resetArTilt();
    switchView("ar");
  }

  function openEditCard(card) {
    currentCard = { ...card };
    const form = $("#editForm");
    ["fullName", "designation", "company", "phone", "email", "website", "address", "whatsapp", "linkedin", "instagram", "facebook"]
      .forEach((field) => {
        form.elements[field].value = card[field] || "";
      });
    $("#rawOcrPre").textContent = card.rawOcrText || "No raw OCR text captured.";
    switchView("edit");
  }

  function saveCurrentCard() {
    if (!currentCard || !currentCard.fullName) {
      showToast("Please add at least a Full Name before saving.");
      openEditCard(currentCard || {});
      return;
    }
    const cards = loadSavedCards();
    if (!currentCard.id) {
      currentCard.id = "card_" + Date.now();
      cards.unshift(currentCard);
    } else {
      const idx = cards.findIndex((c) => c.id === currentCard.id);
      if (idx >= 0) cards[idx] = currentCard;
      else cards.unshift(currentCard);
    }
    persistSavedCards(cards);
    showToast("Saved to browser storage!");
  }

  function exportVCard(card) {
    if (!card) return;
    const lines = [
      "BEGIN:VCARD",
      "VERSION:3.0",
      `FN:${card.fullName || ""}`,
      card.company ? `ORG:${card.company}` : "",
      card.designation ? `TITLE:${card.designation}` : "",
      card.phone ? `TEL;TYPE=CELL:${card.phone}` : "",
      card.email ? `EMAIL:${card.email}` : "",
      card.website ? `URL:${window.CardParser.ensureHttp(card.website)}` : "",
      card.address ? `ADR:;;${card.address};;;;` : "",
      "END:VCARD"
    ].filter(Boolean);

    const blob = new Blob([lines.join("\r\n")], { type: "text/vcard;charset=utf-8" });
    const a = document.createElement("a");
    a.href = URL.createObjectURL(blob);
    a.download = `${(card.fullName || "contact").replace(/\s+/g, "_")}.vcf`;
    a.click();
    URL.revokeObjectURL(a.href);
    showToast("Downloaded .vcf contact file");
  }

  function renderSavedCards() {
    const query = ($("#savedSearchInput").value || "").trim().toLowerCase();
    const cards = loadSavedCards();
    const filtered = cards.filter((c) =>
      [c.fullName, c.company, c.designation, c.email, c.phone]
        .some((v) => (v || "").toLowerCase().includes(query))
    );

    const list = $("#savedCardsList");
    const empty = $("#savedEmptyState");
    list.innerHTML = "";

    if (!filtered.length) {
      empty.hidden = false;
      return;
    }
    empty.hidden = true;

    filtered.forEach((card) => {
      const el = document.createElement("article");
      el.className = "glass-card saved-card-item";
      el.innerHTML = `
        <div>
          <h3>${escapeHtml(card.fullName || "Unnamed")}</h3>
          <p class="ar-role">${escapeHtml(card.designation || "")}</p>
          <p class="ar-company">${escapeHtml(card.company || "")}</p>
        </div>
        <p class="muted small">${escapeHtml(card.phone || card.email || "No contact info")}</p>
        <div class="saved-card-actions">
          <button class="btn btn-primary btn-sm" data-action="ar">View in AR</button>
          <button class="btn btn-secondary btn-sm" data-action="edit">Edit</button>
          <button class="btn btn-ghost btn-sm" data-action="delete">Delete</button>
        </div>
      `;
      el.querySelector('[data-action="ar"]').addEventListener("click", () => {
        backdropDataUrl = "";
        openArDisplay(card);
      });
      el.querySelector('[data-action="edit"]').addEventListener("click", () => openEditCard(card));
      el.querySelector('[data-action="delete"]').addEventListener("click", () => {
        if (confirm(`Delete ${card.fullName || "this card"}?`)) {
          persistSavedCards(loadSavedCards().filter((c) => c.id !== card.id));
          renderSavedCards();
          showToast("Card deleted");
        }
      });
      list.appendChild(el);
    });
  }

  function escapeHtml(str) {
    return String(str).replace(/[&<>"']/g, (m) => ({
      "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
    }[m]));
  }

  function resetArTilt() {
    $("#arHudCard").style.transform = "rotateX(0deg) rotateY(0deg)";
  }

  function initArTilt() {
    const viewport = $("#arViewport");
    const hud = $("#arHudCard");

    viewport.addEventListener("mousemove", (e) => {
      const rect = viewport.getBoundingClientRect();
      const x = (e.clientX - rect.left) / rect.width - 0.5;
      const y = (e.clientY - rect.top) / rect.height - 0.5;
      hud.style.transform = `rotateX(${(-y * 16).toFixed(2)}deg) rotateY(${(x * 18).toFixed(2)}deg)`;
    });

    viewport.addEventListener("mouseleave", resetArTilt);

    if (window.DeviceOrientationEvent) {
      window.addEventListener("deviceorientation", (e) => {
        if (e.beta == null || e.gamma == null) return;
        const rx = Math.max(-14, Math.min(14, (e.beta - 45) * 0.25));
        const ry = Math.max(-14, Math.min(14, e.gamma * 0.3));
        hud.style.transform = `rotateX(${(-rx).toFixed(2)}deg) rotateY(${ry.toFixed(2)}deg)`;
      });
    }
  }

  function init() {
    updateSavedBadge(loadSavedCards().length);
    initArTilt();

    $$("[data-nav]").forEach((btn) => {
      btn.addEventListener("click", () => switchView(btn.dataset.nav));
    });

    $("#btnStartScan").addEventListener("click", () => switchView("scan"));
    $("#btnDemoCard").addEventListener("click", () => {
      backdropDataUrl = SAMPLES.alex.image;
      openArDisplay(window.CardParser.parse(SAMPLES.alex.text));
      showToast("Loaded Alex Johnson AR demo card");
    });

    $("#btnToggleCamera").addEventListener("click", () => {
      if (cameraStream) stopCamera();
      else startCamera();
    });

    $("#btnCaptureScan").addEventListener("click", captureVideoAndScan);

    $("#fileInput").addEventListener("change", (e) => {
      const file = e.target.files?.[0];
      if (!file) return;
      stopCamera();
      const reader = new FileReader();
      reader.onload = () => {
        backdropDataUrl = reader.result;
        const img = $("#previewImage");
        img.src = backdropDataUrl;
        img.hidden = false;
        $("#cameraVideo").hidden = true;
        $("#cameraPlaceholder").hidden = true;
        $("#btnScanUploaded").hidden = false;
      };
      reader.readAsDataURL(file);
    });

    $("#btnScanUploaded").addEventListener("click", () => {
      if (backdropDataUrl) runOcrOnSource(backdropDataUrl);
    });

    $("#btnManualEntry").addEventListener("click", () => {
      backdropDataUrl = "";
      openEditCard({ fullName: "", rawOcrText: "" });
    });

    $$(".sample-item").forEach((item) => {
      item.addEventListener("click", () => {
        const sample = SAMPLES[item.dataset.sample];
        if (!sample) return;
        backdropDataUrl = sample.image || "";
        openArDisplay(window.CardParser.parse(sample.text));
        showToast("Sample card parsed into AR HUD");
      });
    });

    $("#btnRecenterAr").addEventListener("click", resetArTilt);
    $("#btnEditCard").addEventListener("click", () => openEditCard(currentCard || {}));
    $("#btnSaveCard").addEventListener("click", saveCurrentCard);
    $("#btnExportVcf").addEventListener("click", () => exportVCard(currentCard));
    $("#btnBackToAr").addEventListener("click", () => switchView("ar"));

    $("#editForm").addEventListener("submit", (e) => {
      e.preventDefault();
      const data = Object.fromEntries(new FormData(e.target).entries());
      const updated = { ...(currentCard || {}), ...data };
      currentCard = updated;
      saveCurrentCard();
      openArDisplay(updated);
    });

    $("#savedSearchInput").addEventListener("input", renderSavedCards);
  }

  document.addEventListener("DOMContentLoaded", init);
})();
