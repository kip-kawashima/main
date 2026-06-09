package jp.example.suido.nofusho.batch;

import java.util.List;

/**
 * 上下水道督促納付書印刷バッチ処理クラス。
 * 上下水道（上水・下水・上下水）の督促納付書を印刷する。
 */
public class SuidoTokusokuNofusho {

    // eLマーク印字可否
    private static final int ELMARKINJI_ARI = 1;
    // フォーム設定インデックス定数
    private static final int cFORMJOSUI_       = 0;
    private static final int cFORMJOSUIQREL_   = 1;
    private static final int cFORMGESUI_       = 2;
    private static final int cFORMGESUIQREL_   = 3;
    private static final int cFORMJOGESUI_     = 4;
    private static final int cFORMJOGESUIQREL_ = 5;

    /** フォーム設定リスト */
    private static final FormConfig[] FORM_CONFIG = {
        new FormConfig("ESR06041", ConfigId.fileId_ESF06041),   // cFORMJOSUI_
        new FormConfig("ESR06041", ConfigId.fileId_ESF06041),   // cFORMJOSUIQREL_
        new FormConfig("ESR06042", ConfigId.fileId_ESF06042),   // cFORMGESUI_
        new FormConfig("ESR06042", ConfigId.fileId_ESF06042),   // cFORMGESUIQREL_
        new FormConfig("ESR06043", ConfigId.fileId_ESF06043),   // cFORMJOGESUI_
        new FormConfig("ESR06043", ConfigId.fileId_ESF06043),   // cFORMJOGESUIQREL_
    };

    /** 一覧フォーム設定リスト */
    private static final FormConfig[] FORM_CONFIG_LIST = {
        new FormConfig("ESR06044", ConfigId.fileId_ESF06044),   // 上水督促一覧
        new FormConfig("ESR06045", ConfigId.fileId_ESF06045),   // 下水督促一覧
        new FormConfig("ESR06046", ConfigId.fileId_ESF06046),   // 上下水督促一覧
    };

    /**
     * 主処理エントリポイント。
     *
     * @param key      印刷パラメータキー
     * @param writer   納付書帳票ライター
     * @param lwriter  一覧帳票ライター
     * @param fwriter  ファイルライター
     */
    public void printReport(TokusokuNofushoPrintKey key,
                            BatchFormWriter writer,
                            BatchFormWriter lwriter,
                            BatchFormWriter fwriter) {

        // ELマーク印字設定の取得
        int elmarkprint = MakieyaSQL.getCount("GetElmarkPrint",
                new MakieyaSQL.MakieyaArgument().add("batchno", key.getBatchno()),
                int.class);

        // QRコード発行管理テーブルの登録有無を取得
        int qrcodeFlg = MakieyaSQL.getCount("GetCountQrcodeFlg",
                new MakieyaSQL.MakieyaArgument().add("batchno", key.getBatchno()),
                int.class);

        // フォーム情報を設定
        FormConfig targetForm     = getFormConfig(key.getNofushoshu(), elmarkprint, qrcodeFlg);
        FormConfig targetFormList = getFormConfigList(key.getNofushoshu());
        FileConfig targetFileList = getFileConfigList(key.getNofushoshu());

        // 発送リスト作成
        List<NofushoDTO> hassoList = createHassoList(key);

        // 科目別集計リスト作成
        List<SofuDTO> sofuList = createSofuList(key);

        // 納付書印刷
        printNofusho(key, hassoList, writer, lwriter, fwriter,
                targetForm, targetFormList, targetFileList,
                targetForm.getReportId(),
                targetFormList.getReportId(),
                targetFileList.getFileId());

        // 送付リスト出力
        printSofuList(sofuList, lwriter, targetFormList);
    }

    /**
     * 納付書種・eLマーク・QRフラグに応じたフォーム設定を返す。
     *
     * @param nofushoshu 納付書種
     * @param elmarkprint eLマーク印字フラグ
     * @param qrcodeFlg  QRコードフラグ（1:あり、0:なし）
     * @return フォーム設定
     */
    private FormConfig getFormConfig(int nofushoshu, int elmarkprint, int qrcodeFlg) {
        FormConfig targetForm;
        switch (EnumNofushoShuEx.cast(nofushoshu)) {
            case JOSUINOFUSHO:
            case JOSUICVSNOFUSHO:
                if (elmarkprint == ELMARKINJI_ARI && qrcodeFlg != 0) {
                    targetForm = FORM_CONFIG[cFORMJOSUIQREL_];
                } else {
                    targetForm = FORM_CONFIG[cFORMJOSUI_];
                }
                break;
            case GESUINOFUSHO:
            case GESUICVSNOFUSHO:
                if (elmarkprint == ELMARKINJI_ARI && qrcodeFlg != 0) {
                    targetForm = FORM_CONFIG[cFORMGESUIQREL_];
                } else {
                    targetForm = FORM_CONFIG[cFORMGESUI_];
                }
                break;
            case JOGESUINOFUSHO:
            case JOGESUICVSNOFUSHO:
                if (elmarkprint == ELMARKINJI_ARI && qrcodeFlg != 0) {
                    targetForm = FORM_CONFIG[cFORMJOGESUIQREL_];
                } else {
                    targetForm = FORM_CONFIG[cFORMJOGESUI_];
                }
                break;
            default:
                targetForm = FORM_CONFIG[cFORMJOSUI_];
                break;
        }
        return targetForm;
    }

    /**
     * 納付書種に応じた一覧フォーム設定を返す。
     *
     * @param nofushoshu 納付書種
     * @return 一覧フォーム設定
     */
    private FormConfig getFormConfigList(int nofushoshu) {
        FormConfig targetFormList;
        switch (EnumNofushoShuEx.cast(nofushoshu)) {
            case JOSUINOFUSHO:
            case JOSUICVSNOFUSHO:
                targetFormList = FORM_CONFIG_LIST[0];
                break;
            case GESUINOFUSHO:
            case GESUICVSNOFUSHO:
                targetFormList = FORM_CONFIG_LIST[1];
                break;
            case JOGESUINOFUSHO:
            case JOGESUICVSNOFUSHO:
                targetFormList = FORM_CONFIG_LIST[2];
                break;
            default:
                targetFormList = FORM_CONFIG_LIST[0];
                break;
        }
        return targetFormList;
    }

    /**
     * 納付書種に応じたファイル設定を返す。
     *
     * @param nofushoshu 納付書種
     * @return ファイル設定
     */
    private FileConfig getFileConfigList(int nofushoshu) {
        switch (EnumNofushoShuEx.cast(nofushoshu)) {
            case JOSUINOFUSHO:
            case JOSUICVSNOFUSHO:
                return new FileConfig(ConfigId.fileId_ESF06047, "ESF06047");
            case GESUINOFUSHO:
            case GESUICVSNOFUSHO:
                return new FileConfig(ConfigId.fileId_ESF06048, "ESF06048");
            case JOGESUINOFUSHO:
            case JOGESUICVSNOFUSHO:
                return new FileConfig(ConfigId.fileId_ESF06049, "ESF06049");
            default:
                return new FileConfig(ConfigId.fileId_ESF06047, "ESF06047");
        }
    }

    /**
     * 督促納付書用の発送リストを作成する。
     *
     * @param key 印刷パラメータキー
     * @return 発送リスト
     */
    private List<NofushoDTO> createHassoList(TokusokuNofushoPrintKey key) {
        MakieyaSQL.MakieyaArgument arg = new MakieyaSQL.MakieyaArgument()
                .add("batchno",      key.getBatchno())
                .add("nofushoshu",   key.getNofushoshu())
                .add("orderKbn",     key.getOrderKbn())
                .add("nokigenFrom",  key.getNokigenFrom())
                .add("nokigenTo",    key.getNokigenTo());
        return MakieyaSQL.selectList("GetSuidoTokusokuNofushoHassoList", arg, NofushoDTO.class);
    }

    /**
     * 科目別送付リストを作成する。
     *
     * @param key 印刷パラメータキー
     * @return 送付リスト
     */
    private List<SofuDTO> createSofuList(TokusokuNofushoPrintKey key) {
        MakieyaSQL.MakieyaArgument arg = new MakieyaSQL.MakieyaArgument()
                .add("batchno",    key.getBatchno())
                .add("nofushoshu", key.getNofushoshu());
        return MakieyaSQL.selectList("GetSuidoTokusokuNofushoSofuList", arg, SofuDTO.class);
    }

    /**
     * 納付書を印刷する。
     *
     * @param key            印刷パラメータキー
     * @param dataList       印刷データリスト
     * @param writer         納付書帳票ライター
     * @param lwriter        一覧帳票ライター
     * @param fwriter        ファイルライター
     * @param targetForm     帳票フォーム設定
     * @param targetFormList 一覧帳票フォーム設定
     * @param targetFileList ファイル設定
     * @param reportName     スプール名（納付書）
     * @param reportLName    スプール名（一覧）
     * @param reportFName    スプール名（ファイル）
     */
    private void printNofusho(TokusokuNofushoPrintKey key,
                              List<NofushoDTO> dataList,
                              BatchFormWriter writer,
                              BatchFormWriter lwriter,
                              BatchFormWriter fwriter,
                              FormConfig targetForm,
                              FormConfig targetFormList,
                              FileConfig targetFileList,
                              String reportName,
                              String reportLName,
                              String reportFName) {

        int count     = 0;
        int printPage = 1;
        String skbtid = "";

        for (NofushoDTO dto : dataList) {
            count++;

            // 帳票整理番号の取得
            String chohyoSeiriNo = ChohyoSeiriNoManager.getInstance()
                    .insert(targetForm.getReportId(), dto.getPersonno());

            // 標準納付書DTOの編集
            StdNofushoFormDTOEx nofu = BatchNofushoUtils.editStdNofusho(
                    dto, EnumNofuShoriKbn.NOMAL.getValue(),
                    targetForm.getReportId(), reportName, printPage,
                    count, skbtid, chohyoSeiriNo);

            // eLマーク印字（1枚2頁印字のため Map 印字）
            if (count % 2 == 0) {
                writer.printField("ImgeLMark1", nofu.getImgelmark());
            } else {
                writer.printField("ImgeLMark", nofu.getImgelmark());
                writer.printField("ImgeLMark1", null);
            }

            // 水道納付書対応
            if (key.getNofushoshu() >= EnumNofushoShuEx.JOSUINOFUSHO.getValue()
                    && key.getNofushoshu() <= EnumNofushoShuEx.JOGESUICVSNOFUSHO.getValue()) {

                BatchNofushoUtilsEx batchUtilEx = new BatchNofushoUtilsEx();
                SuidoCvsNofushoFormDTO suidonofu = batchUtilEx.getSuidoNofusho(dto);
                writer.print(suidonofu);
            }

            // 納付書の出力
            writer.printLine(nofu);

            printPage++;
        }
    }

    /**
     * 送付リストを印刷する。
     *
     * @param sofuList       送付リスト
     * @param lwriter        一覧帳票ライター
     * @param targetFormList 一覧帳票フォーム設定
     */
    private void printSofuList(List<SofuDTO> sofuList,
                               BatchFormWriter lwriter,
                               FormConfig targetFormList) {
        for (SofuDTO sofu : sofuList) {
            SofuFormDTO sofuDto = BatchNofushoUtils.editSofu(sofu, targetFormList.getReportId());
            lwriter.printLine(sofuDto);
        }
    }
}
