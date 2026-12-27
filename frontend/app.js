const API_BASE = "http://localhost:8080";

const form = document.getElementById("shorten-form");
const input = document.getElementById("url-input");
const result = document.getElementById("result");

form.addEventListener("submit", async (e) => {
  e.preventDefault();
  result.innerHTML = "";

  try {
    const res = await fetch(`${API_BASE}/shorten`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ url: input.value.trim() }),
    });
    const data = await res.json();

    if (!res.ok) {
      result.innerHTML = `<p class="error">${data.error || "Failed to shorten URL"}</p>`;
      return;
    }

    result.innerHTML = `<p>Short URL: <a href="${data.shortUrl}" target="_blank" rel="noopener">${data.shortUrl}</a></p>`;
  } catch (err) {
    result.innerHTML = `<p class="error">Network error reaching backend.</p>`;
  }
});
