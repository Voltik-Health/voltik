package handler

import (
	"context"
	"errors"

	openapi_types "github.com/oapi-codegen/runtime/types"

	"github.com/voltik/voltik/backend/internal/api"
	"github.com/voltik/voltik/backend/internal/domain"
)

// irisLanguage is the language asked for, Portuguese when left out.
func irisLanguage(l *api.IrisLanguage) (string, error) {
	switch {
	case l == nil:
		return string(api.Pt), nil
	case !l.Valid():
		return "", domain.Invalid("language", "must be pt or en")
	}
	return string(*l), nil
}

func (s *Server) CreateIrisMessage(ctx context.Context, req api.CreateIrisMessageRequestObject) (api.CreateIrisMessageResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	if req.Body == nil {
		return nil, noBody()
	}
	language, err := irisLanguage(req.Body.Language)
	if err != nil {
		return nil, err
	}
	m, err := s.iris.Ask(ctx, a, req.Body.Question, language)
	if err != nil {
		return nil, err
	}
	return api.CreateIrisMessage201JSONResponse{
		Id: m.ID, Question: m.Question, Answer: m.Answer, Rating: nullableAs[api.IrisRating](m.Rating), CreatedAt: m.CreatedAt.UTC(),
	}, nil
}

func (s *Server) RateIrisMessage(ctx context.Context, req api.RateIrisMessageRequestObject) (api.RateIrisMessageResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	if req.Body == nil {
		return nil, noBody()
	}
	if !req.Body.Rating.Valid() {
		return nil, domain.Invalid("rating", "must be helpful, not_helpful or incorrect")
	}
	if err := s.iris.Rate(ctx, a, req.MessageId, string(req.Body.Rating)); err != nil {
		return nil, err
	}
	return api.RateIrisMessage204Response{}, nil
}

func (s *Server) GetIrisInsight(ctx context.Context, req api.GetIrisInsightRequestObject) (api.GetIrisInsightResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	language, err := irisLanguage(req.Params.Language)
	if err != nil {
		return nil, err
	}
	date, text, err := s.iris.Insight(ctx, a, language)
	if errors.Is(err, domain.ErrNotFound) {
		return api.GetIrisInsight204Response{}, nil
	}
	if err != nil {
		return nil, err
	}
	return api.GetIrisInsight200JSONResponse{Date: openapi_types.Date{Time: date}, Text: text}, nil
}

func (s *Server) CreateReportIrisSummary(ctx context.Context, req api.CreateReportIrisSummaryRequestObject) (api.CreateReportIrisSummaryResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	r, err := s.history.SummarizeReport(ctx, a, req.ReportId)
	if err != nil {
		return nil, err
	}
	return api.CreateReportIrisSummary200JSONResponse(toReport(r)), nil
}
