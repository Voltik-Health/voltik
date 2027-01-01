package handler

import (
	"context"
	"net/http"
	"net/url"

	"github.com/voltik/voltik/backend/internal/api"
)

// Dexcom accounts (UC082, ADR 0015).

func (s *Server) StartDexcomConnection(ctx context.Context, req api.StartDexcomConnectionRequestObject) (api.StartDexcomConnectionResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	address, err := s.dexcom.Start(ctx, a, req.Params.Replace != nil && *req.Params.Replace)
	if err != nil {
		return nil, err
	}
	return api.StartDexcomConnection200JSONResponse{AuthorizationUrl: address}, nil
}

func (s *Server) FinishDexcomConnection(ctx context.Context, req api.FinishDexcomConnectionRequestObject) (api.FinishDexcomConnectionResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	if req.Body == nil {
		return nil, noBody()
	}
	d, err := s.dexcom.Finish(ctx, a, req.Body.Code, req.Body.State)
	if err != nil {
		return nil, err
	}
	return api.FinishDexcomConnection200JSONResponse(toDevice(d)), nil
}

// appScheme opens the app of this environment from the browser. The Android
// flavors declare the same names (apps/android/app/build.gradle.kts).
func (s *Server) appScheme() string {
	if s.environment == "production" {
		return "voltik"
	}
	return "voltik-staging"
}

// dexcomCallback is where Dexcom sends the browser after the patient decides.
// Nobody is signed in there, so it connects nothing: it hands the answer to
// the app, with the code sealed, and the app finishes as the patient who asked.
func (s *Server) dexcomCallback(w http.ResponseWriter, r *http.Request) {
	in, out := r.URL.Query(), url.Values{}
	for _, k := range []string{"code", "state", "error"} {
		if v := in.Get(k); v != "" {
			out.Set(k, v)
		}
	}
	if !out.Has("code") && !out.Has("error") {
		s.writeError(w, r, &badRequest{message: "Dexcom sends a code or an error to this address."})
		return
	}
	if out.Has("code") {
		sealed, err := s.dexcom.Seal(out.Get("code"), out.Get("state"))
		if err != nil {
			s.writeError(w, r, err)
			return
		}
		out.Set("code", sealed)
	}
	w.Header().Set("Cache-Control", "no-store")
	w.Header().Set("Referrer-Policy", "no-referrer") // the address has the code
	w.Header().Set("Location", s.appScheme()+"://dexcom?"+out.Encode())
	w.WriteHeader(http.StatusFound)
}
